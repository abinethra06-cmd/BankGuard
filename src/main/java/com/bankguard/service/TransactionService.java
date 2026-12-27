package com.bankguard.service;

import com.bankguard.config.AppConfig;
import com.bankguard.config.Database;
import com.bankguard.config.SystemSettings;
import com.bankguard.dto.Page;
import com.bankguard.dto.RuleResult;
import com.bankguard.dto.TransactionDetails;
import com.bankguard.dto.TransactionFilter;
import com.bankguard.dto.TransactionRequest;
import com.bankguard.exception.AccountFrozenException;
import com.bankguard.exception.AccountInactiveException;
import com.bankguard.exception.AuthenticationException;
import com.bankguard.exception.AuthorizationException;
import com.bankguard.exception.BankGuardException;
import com.bankguard.exception.DuplicateTransactionException;
import com.bankguard.exception.InsufficientBalanceException;
import com.bankguard.exception.InvalidAccountException;
import com.bankguard.exception.InvalidTransactionException;
import com.bankguard.exception.TransactionLimitExceededException;
import com.bankguard.exception.ValidationException;
import com.bankguard.fraud.engine.FraudAssessment;
import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.fraud.engine.FraudEngine;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.Account;
import com.bankguard.model.AlertStatus;
import com.bankguard.model.Beneficiary;
import com.bankguard.model.FraudAlert;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.Role;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.repository.TransactionRepository;
import com.bankguard.security.Masking;
import com.bankguard.security.Session;
import com.bankguard.util.Dates;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.validation.Validator;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Moves simulated money. Order of each payment: PIN, row locks, checks, fraud engine, then the decision.
 * Balances change only for the status APPROVED, together with the ledger entries, in one database transaction.
 */
public final class TransactionService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int HISTORY_DAYS = 90;
    private static final int MAX_CODES = 3;
    private final ServiceContext x;
    private final AuthService auth;
    private final FraudEngine engine;

    public TransactionService(ServiceContext x, AuthService auth, FraudEngine engine) {
        this.x = x;
        this.auth = auth;
        this.engine = engine;
    }

    // ---- new transactions

    public TransactionDetails submit(Session s, TransactionRequest q) {
        x.sessions().require(s, Role.CUSTOMER);
        BigDecimal amount = Money.positive(q.amount());
        String description = q.description() == null || q.description().isBlank() ? null : Validator.text(q.description(), "Description", 200);
        String receiverNumber = q.type() == TransactionType.TRANSFER ? Validator.accountNumber(q.receiverNumber()) : null;
        if (q.idempotencyKey() == null || q.idempotencyKey().isBlank()) throw new InvalidTransactionException("The request has no idempotency key.");
        // Hashing takes a moment, so it happens before any row is locked.
        if (q.type() != TransactionType.DEPOSIT) auth.verifyPin(s, q.pin());
        try {
            long id = x.db().inTransaction(c -> execute(c, s, q, amount, receiverNumber, description));
            TransactionDetails done = details(id);
            publishBothSides(done.transaction());
            return done;
        } catch (InsufficientBalanceException | TransactionLimitExceededException | AccountFrozenException | AccountInactiveException e) {
            recordFailure(s, q, amount, receiverNumber, description, e.getMessage());
            throw e;
        }
    }

    private long execute(Connection c, Session s, TransactionRequest q, BigDecimal amount, String receiverNumber, String description) throws SQLException {
        Instant now = x.now();
        SystemSettings settings = x.settings(c);
        Account receiver = receiverNumber == null ? null : x.accounts().findByNumber(c, receiverNumber).orElseThrow(() -> new InvalidAccountException("No BankGuard account has this number."));
        Map<Long, Account> locked = lockInOrder(c, q.accountId(), receiver == null ? null : receiver.id());
        Account own = locked.get(q.accountId());
        x.sessions().requireOwner(s, own.customerId());
        if (!x.users().findById(c, s.userId()).orElseThrow().active()) throw new AuthorizationException("This login is deactivated. Contact the bank.");
        // Checked after the lock: a second click has waited and now sees the first transaction.
        Optional<String> earlier = x.transactions().referenceOfKey(c, q.idempotencyKey());
        if (earlier.isPresent()) throw new DuplicateTransactionException("This request was already processed as " + earlier.get() + ".");

        FraudAssessment risk = null;
        TransactionStatus status = TransactionStatus.APPROVED;
        Account to = receiver == null ? null : locked.get(receiver.id());
        if (q.type() == TransactionType.DEPOSIT) {
            TransactionPolicy.deposit(own, amount, settings);
        } else {
            TransactionPolicy.outgoing(q.type(), own, to, amount, sentToday(c, own.id(), q.type(), now), settings);
            List<RuleConfig> rules = x.fraud().rules(c);
            risk = engine.evaluate(context(c, s, q, amount, to, settings, rules, now), rules, settings.risk());
            status = risk.decision();
        }
        boolean deposit = q.type() == TransactionType.DEPOSIT;
        long id;
        try {
            id = x.transactions().insert(c, new TransactionRepository.NewTransaction(newReference(), q.idempotencyKey(), q.type(), amount, deposit ? null : own.id(), deposit ? (Long) own.id() : to == null ? null : (Long) to.id(),
                    s.userId(), status, risk, description, null, q.device(), q.location()), now);
        } catch (SQLException e) {
            if (Database.isDuplicate(e)) throw new DuplicateTransactionException("This request was already processed.");
            throw e;
        }
        Transaction t = x.transactions().find(c, id).orElseThrow();
        if (status == TransactionStatus.APPROVED) post(c, t, deposit ? null : own, deposit ? own : to, now);
        if (status == TransactionStatus.PENDING_REVIEW || status == TransactionStatus.BLOCKED) raiseAlert(c, t, "ENGINE", now);
        announce(c, t, now);
        x.system().audit(c, s, q.type().name(), "TRANSACTION", id, status != TransactionStatus.BLOCKED, t.reference() + ", " + Money.format(amount) + ", " + Text.label(status), now);
        return id;
    }

    /** Always the smaller id first. Two opposite transfers then wait for each other instead of blocking each other forever. */
    private Map<Long, Account> lockInOrder(Connection c, Long... ids) throws SQLException {
        List<Long> sorted = new ArrayList<>(Arrays.stream(ids).filter(i -> i != null).distinct().sorted().toList());
        Map<Long, Account> locked = new HashMap<>();
        for (long id : sorted) {
            if (x.accounts().find(c, id).isEmpty()) throw new InvalidAccountException("This account does not exist.");
            locked.put(id, x.accounts().lock(c, id));
        }
        return locked;
    }

    private BigDecimal sentToday(Connection c, long accountId, TransactionType type, Instant now) throws SQLException {
        return x.transactions().sentSince(c, accountId, type, Dates.startOfDay(Dates.date(now)));
    }

    /** Collects what the fraud rules need to know. */
    private FraudContext context(Connection c, Session s, TransactionRequest q, BigDecimal amount, Account to, SystemSettings settings, List<RuleConfig> rules, Instant now) throws SQLException {
        Map<String, RuleConfig> byId = rules.stream().collect(Collectors.toMap(RuleConfig::id, r -> r));
        Instant firstSeen = x.users().seeDevice(c, s.customerId(), q.device(), now);
        Instant added = to == null ? null : to.customerId() == s.customerId() ? to.createdAt() : x.accounts().activeBeneficiary(c, s.customerId(), to.id()).map(Beneficiary::createdAt).orElse(null);
        int alerts = to == null ? 0 : x.fraud().receiverAlerts(c, to.id(), now.minus(Duration.ofMinutes(byId.get("SUSPICIOUS_BENEFICIARY").windowMinutes())));
        return new FraudContext(q.type(), amount, now, AppConfig.ZONE, q.device(), firstSeen, q.location(), to == null ? null : to.number(), added, settings.perTransaction(),
                x.transactions().history(c, s.customerId(), now.minus(Duration.ofDays(HISTORY_DAYS)), 2000),
                x.users().failedLogins(c, s.userId(), now.minus(Duration.ofMinutes(byId.get("FAILED_LOGINS").windowMinutes()))), alerts);
    }

    /** The only place where money moves. Debit and credit happen in the same database transaction or not at all. */
    private void post(Connection c, Transaction t, Account from, Account to, Instant now) throws SQLException {
        if (from != null) x.accounts().post(c, from, t.id(), "DEBIT", t.amount(), now);
        if (to != null) x.accounts().post(c, to, t.id(), "CREDIT", t.amount(), now);
    }

    private void raiseAlert(Connection c, Transaction t, String source, Instant now) throws SQLException {
        long id = x.fraud().addAlert(c, t.id(), source, t.riskScore() == null ? 0 : t.riskScore(), t.riskCategory() == null ? RiskCategory.LOW : t.riskCategory(), now);
        x.system().audit(c, null, "FRAUD_ALERT_CREATED", "ALERT", id, true, t.reference() + ", " + Text.label(source), now);
        for (long analyst : x.users().idsWithRole(c, Role.ANALYST))
            x.system().notify(c, analyst, "FRAUD", "New fraud alert", t.reference() + " over " + Money.format(t.amount()) + ", risk score " + (t.riskScore() == null ? "not available" : t.riskScore()) + ".", now);
    }

    /** Tells both sides about the current state of the transaction. */
    private void announce(Connection c, Transaction t, Instant now) throws SQLException {
        String what = Text.label(t.type()) + " of " + Money.format(t.amount()) + " (" + t.reference() + ")";
        switch (t.status()) {
            case APPROVED -> {
                x.system().notify(c, t.initiatedBy(), "TRANSACTION", Text.label(t.type()) + " successful", what + " was completed.", now);
                if (t.type() == TransactionType.TRANSFER) {
                    Account to = x.accounts().find(c, t.receiverId()).orElseThrow();
                    if (to.ownerUserId() != t.initiatedBy()) x.system().notify(c, to.ownerUserId(), "TRANSACTION", "Money received", Money.format(t.amount()) + " arrived in account " + Masking.account(to.number()) + " (" + t.reference() + ").", now);
                }
            }
            case VERIFICATION_REQUIRED -> x.system().notify(c, t.initiatedBy(), "FRAUD", "Verification needed", what + " needs a simulated verification code. No money was moved yet.", now);
            case PENDING_REVIEW -> x.system().notify(c, t.initiatedBy(), "FRAUD", "Transaction under review", what + " looks unusual. A fraud analyst checks it. No money was moved yet.", now);
            case BLOCKED -> x.system().notify(c, t.initiatedBy(), "FRAUD", "Transaction blocked", what + " was blocked for your safety. No money was moved.", now);
            case REJECTED -> x.system().notify(c, t.initiatedBy(), "FRAUD", "Transaction rejected", what + " was rejected. No money was moved.", now);
            case FAILED -> x.system().notify(c, t.initiatedBy(), "TRANSACTION", "Transaction failed", what + " failed: " + t.failureReason(), now);
            case CANCELLED -> x.system().notify(c, t.initiatedBy(), "TRANSACTION", "Transaction cancelled", what + " was cancelled. No money was moved.", now);
        }
    }

    /** The main transaction was rolled back. This writes a FAILED row in a new one, so the customer can see what happened. */
    private void recordFailure(Session s, TransactionRequest q, BigDecimal amount, String receiverNumber, String description, String reason) {
        x.db().inTransaction(c -> {
            Instant now = x.now();
            Account own = x.accounts().find(c, q.accountId()).orElseThrow();
            if (own.customerId() != s.customerId() || x.transactions().referenceOfKey(c, q.idempotencyKey()).isPresent()) return null;
            boolean deposit = q.type() == TransactionType.DEPOSIT;
            Long to = deposit ? (Long) own.id() : receiverNumber == null ? null : x.accounts().findByNumber(c, receiverNumber).map(Account::id).orElse(null);
            long id = x.transactions().insert(c, new TransactionRepository.NewTransaction(newReference(), q.idempotencyKey(), q.type(), amount, deposit ? null : own.id(), to, s.userId(),
                    TransactionStatus.FAILED, null, description, reason, q.device(), q.location()), now);
            announce(c, x.transactions().find(c, id).orElseThrow(), now);
            x.system().audit(c, s, q.type().name(), "TRANSACTION", id, false, Text.cut(reason, 300), now);
            return null;
        });
        x.center().publish(s.userId());
    }

    /** Twelve random characters, for example BG-K7M2QX9TRA4C. The database refuses the unlikely duplicate. */
    private static String newReference() {
        String letters = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder b = new StringBuilder("BG-");
        for (int i = 0; i < 12; i++) b.append(letters.charAt(RANDOM.nextInt(letters.length())));
        return b.toString();
    }

    private void publishBothSides(Transaction t) {
        x.center().publish(t.initiatedBy());
        if (t.receiverId() != null) x.db().read(c -> x.accounts().find(c, t.receiverId())).map(Account::ownerUserId).filter(id -> id != t.initiatedBy()).ifPresent(x.center()::publish);
        if (t.status() == TransactionStatus.PENDING_REVIEW || t.status() == TransactionStatus.BLOCKED || t.status() == TransactionStatus.REJECTED) x.db().read(c -> x.users().idsWithRole(c, Role.ANALYST)).forEach(x.center()::publish);
    }

    // ---- medium risk: simulated verification

    /** Creates a new code and returns it once, because this project has no real SMS. Only the hash is stored. */
    public String issueCode(Session s, long transactionId) {
        x.sessions().require(s, Role.CUSTOMER);
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        String hash = x.hasher().hash(code.toCharArray());
        x.db().inTransaction(c -> {
            Transaction t = ownWaiting(c, s, transactionId);
            x.transactions().saveChallenge(c, t.id(), hash, x.now().plus(x.settings(c).verificationTime()), x.now());
            x.system().audit(c, s, "VERIFICATION_CODE_ISSUED", "TRANSACTION", t.id(), true, "Simulated code", x.now());
            return null;
        });
        return code;
    }

    private Transaction ownWaiting(Connection c, Session s, long id) throws SQLException {
        Transaction t = x.transactions().lock(c, id);
        requireInitiator(c, s, t);
        if (t.status() != TransactionStatus.VERIFICATION_REQUIRED) throw new InvalidTransactionException("The transaction " + t.reference() + " does not wait for a code. Its status is: " + Text.label(t.status()) + ".");
        return t;
    }

    private void requireInitiator(Connection c, Session s, Transaction t) throws SQLException {
        long account = t.senderId() != null ? t.senderId() : t.receiverId();
        x.sessions().requireOwner(s, x.accounts().find(c, account).orElseThrow().customerId());
    }

    public TransactionDetails confirm(Session s, long transactionId, String codeInput) {
        x.sessions().require(s, Role.CUSTOMER);
        String code = codeInput == null ? "" : codeInput.strip();
        if (!code.matches("\\d{6}")) throw new ValidationException("Enter the 6-digit code.");
        TransactionRepository.Challenge known = x.db().read(c -> x.transactions().challenge(c, transactionId)).orElseThrow(() -> new InvalidTransactionException("Ask for a code first."));
        boolean correct = x.hasher().verify(code.toCharArray(), known.hash());
        BankGuardException problem = x.db().inTransaction(c -> {
            Instant now = x.now();
            Transaction t = ownWaiting(c, s, transactionId);
            TransactionRepository.Challenge ch = x.transactions().challenge(c, transactionId).orElseThrow();
            if (now.isAfter(ch.expiresAt()) || !ch.hash().equals(known.hash())) return new InvalidTransactionException("This code is no longer valid. Ask for a new one.");
            if (!correct) {
                x.transactions().countChallengeAttempt(c, transactionId, now);
                x.system().audit(c, s, "VERIFICATION", "TRANSACTION", transactionId, false, "Wrong code, attempt " + (ch.attempts() + 1), now);
                if (ch.attempts() + 1 < MAX_CODES) return new AuthenticationException("The code is wrong. " + (MAX_CODES - ch.attempts() - 1) + " attempts left.");
                finish(c, t, TransactionStatus.REJECTED, "Three wrong verification codes", null, now);
                raiseAlert(c, t, "ENGINE", now);
                return new AuthenticationException("Three wrong codes. The transaction was rejected and a fraud analyst was informed.");
            }
            x.system().audit(c, s, "VERIFICATION", "TRANSACTION", transactionId, true, t.reference(), now);
            return complete(c, t, null, now);
        });
        TransactionDetails d = details(transactionId);
        publishBothSides(d.transaction());
        if (problem != null) throw problem;
        return d;
    }

    /**
     * Pending policy: money is not reserved while a transaction waits. So balance, account status and limits are checked again here.
     * Returns the problem if the check fails (the transaction becomes FAILED), or null after success.
     */
    private BankGuardException complete(Connection c, Transaction t, Long decidedBy, Instant now) throws SQLException {
        Map<Long, Account> locked = lockInOrder(c, t.senderId(), t.receiverId());
        Account from = locked.get(t.senderId());
        Account to = t.receiverId() == null ? null : locked.get(t.receiverId());
        try {
            TransactionPolicy.outgoing(t.type(), from, to, t.amount(), sentToday(c, from.id(), t.type(), now), x.settings(c));
        } catch (BankGuardException e) {
            finish(c, t, TransactionStatus.FAILED, Text.cut(e.getMessage(), 250), decidedBy, now);
            return e;
        }
        finish(c, t, TransactionStatus.APPROVED, null, decidedBy, now);
        post(c, t, from, to, now);
        return null;
    }

    private void finish(Connection c, Transaction t, TransactionStatus to, String reason, Long decidedBy, Instant now) throws SQLException {
        x.transactions().changeStatus(c, t, to, reason, decidedBy, now);
        x.transactions().removeChallenge(c, t.id());
        announce(c, x.transactions().find(c, t.id()).orElseThrow(), now);
    }

    public void cancel(Session s, long transactionId) {
        x.sessions().require(s, Role.CUSTOMER);
        x.db().inTransaction(c -> {
            Transaction t = x.transactions().lock(c, transactionId);
            requireInitiator(c, s, t);
            finish(c, t, TransactionStatus.CANCELLED, "Cancelled by the customer", null, x.now());
            x.system().audit(c, s, "TRANSACTION_CANCELLED", "TRANSACTION", t.id(), true, t.reference(), x.now());
            return null;
        });
        x.center().publish(s.userId());
    }

    // ---- high risk: decision by an analyst

    /** The row lock and the status check together make sure that the money moves at most once. */
    public TransactionDetails decide(Session s, long transactionId, boolean approve, String noteInput) {
        x.sessions().require(s, Role.ANALYST);
        String note = Validator.text(noteInput, "Reason", 5, 1000);
        BankGuardException problem = x.db().inTransaction(c -> {
            Instant now = x.now();
            Transaction t = x.transactions().lock(c, transactionId);
            if (t.status() != TransactionStatus.PENDING_REVIEW) throw new InvalidTransactionException("The transaction " + t.reference() + " does not wait for a decision. Its status is: " + Text.label(t.status()) + ".");
            FraudAlert alert = x.fraud().alertOf(c, transactionId).orElseThrow();
            if (alert.status() != AlertStatus.UNDER_INVESTIGATION || alert.assignedTo() != s.userId()) throw new InvalidTransactionException("Take the alert and start the investigation before you decide.");
            BankGuardException e = null;
            if (approve) e = complete(c, t, s.userId(), now);
            else finish(c, t, TransactionStatus.REJECTED, "Rejected by a fraud analyst", s.userId(), now);
            String result = !approve ? "TRANSACTION_REJECTED" : e == null ? "TRANSACTION_APPROVED" : "TRANSACTION_APPROVAL_FAILED";
            x.fraud().addStep(c, alert.id(), s.userId(), result, e == null ? note : note + " (" + e.getMessage() + ")", now);
            x.system().audit(c, s, result, "TRANSACTION", transactionId, e == null, t.reference(), now);
            return e;
        });
        TransactionDetails d = details(transactionId);
        publishBothSides(d.transaction());
        if (problem != null) throw new InvalidTransactionException("The approval was saved, but the payment failed: " + problem.getMessage());
        return d;
    }

    // ---- reading

    public Page<Transaction> history(Session s, Long accountId, TransactionFilter f, int page, int size) {
        x.sessions().require(s, Role.CUSTOMER);
        TransactionFilter own = new TransactionFilter(f.text(), f.type(), f.status(), null, f.from(), f.to(), f.minAmount(), f.maxAmount(), f.sort() == TransactionFilter.Sort.RISK ? TransactionFilter.Sort.NEWEST : f.sort());
        Page<Transaction> p = x.db().read(c -> x.transactions().search(c, s.customerId(), accountId, own, page, size));
        List<Long> mine = x.db().read(c -> x.accounts().ofCustomer(c, s.customerId())).stream().map(Account::id).toList();
        return new Page<>(p.rows().stream().map(t -> hideInternals(t, mine)).toList(), p.total(), p.number(), p.size());
    }

    public Page<Transaction> all(Session s, TransactionFilter f, int page, int size) {
        x.sessions().require(s, Role.ADMIN, Role.ANALYST);
        return x.db().read(c -> x.transactions().search(c, null, null, f, page, size));
    }

    /** Customers do not see the score and weights, because this would help a fraudster to stay below the limits. */
    private static Transaction hideInternals(Transaction t, List<Long> mine) {
        String sender = t.senderId() == null || mine.contains(t.senderId()) ? t.senderNumber() : Masking.account(t.senderNumber());
        return new Transaction(t.id(), t.reference(), t.type(), t.amount(), t.senderId(), sender, t.senderName(), t.receiverId(), t.receiverNumber(), t.receiverName(), t.initiatedBy(), t.status(),
                null, null, null, t.description(), t.failureReason(), t.device(), t.location(), t.createdAt(), t.completedAt());
    }

    private TransactionDetails details(long id) {
        return x.db().read(c -> {
            Transaction t = x.transactions().find(c, id).orElseThrow(() -> new InvalidTransactionException("This transaction does not exist."));
            return new TransactionDetails(t, x.transactions().rules(c, id), t.riskCategory() == null ? "No fraud check for this transaction." : RiskThresholds.action(t.riskCategory()));
        });
    }

    /** Staff see everything. Customers see their own transactions with the names of the triggered rules, without points. */
    public TransactionDetails details(Session s, long id) {
        x.sessions().require(s, Role.values());
        TransactionDetails d = details(id);
        if (s.role() != Role.CUSTOMER) return d;
        List<Long> mine = x.db().read(c -> x.accounts().ofCustomer(c, s.customerId())).stream().map(Account::id).toList();
        Transaction t = d.transaction();
        boolean initiator = t.senderId() == null ? mine.contains(t.receiverId()) : mine.contains(t.senderId());
        boolean received = t.receiverId() != null && mine.contains(t.receiverId()) && t.status() == TransactionStatus.APPROVED;
        if (!initiator && !received) throw new AuthorizationException("This record belongs to another customer.");
        List<RuleResult> names = initiator ? d.rules().stream().filter(RuleResult::triggered).map(r -> new RuleResult(r.ruleId(), r.ruleName(), true, 0, "")).toList() : List.of();
        return new TransactionDetails(hideInternals(t, mine), names, "");
    }
}
