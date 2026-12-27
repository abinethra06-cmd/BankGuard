package com.bankguard.service;

import com.bankguard.dto.AlertFilter;
import com.bankguard.dto.CustomerPattern;
import com.bankguard.dto.RulePerformance;
import com.bankguard.exception.AuthorizationException;
import com.bankguard.exception.InvalidTransactionException;
import com.bankguard.exception.ValidationException;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.AlertStatus;
import com.bankguard.model.Customer;
import com.bankguard.model.FraudAlert;
import com.bankguard.model.InvestigationRecord;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.Role;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.security.Session;
import com.bankguard.util.Dates;
import com.bankguard.util.Money;
import com.bankguard.validation.Validator;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Work of the fraud analysts: alerts, notes, outcomes and rule settings. Customers can report a transaction here. */
public final class InvestigationService {
    private final ServiceContext x;

    public InvestigationService(ServiceContext x) { this.x = x; }

    public List<FraudAlert> alerts(Session s, AlertFilter filter) {
        x.sessions().require(s, Role.ANALYST);
        return x.db().read(c -> x.fraud().alerts(c, null, filter, false, 500));
    }

    /** Open work, most urgent first. */
    public List<FraudAlert> queue(Session s, AlertFilter filter) {
        x.sessions().require(s, Role.ANALYST);
        return new InvestigationQueue(x.db().read(c -> x.fraud().alerts(c, null, filter, true, 1000))).drain();
    }

    /** A customer sees that a case exists and how it ended, but not the score and not the notes. */
    public List<FraudAlert> myAlerts(Session s) {
        x.sessions().require(s, Role.CUSTOMER);
        return x.db().read(c -> x.fraud().alerts(c, s.customerId(), AlertFilter.none(), false, 200)).stream()
                .map(a -> new FraudAlert(a.id(), a.transactionId(), a.reference(), a.source(), a.type(), a.amount(), a.customerId(), a.customerName(), a.customerCode(), 0, null, a.status(), a.outcome(),
                        null, null, a.transactionStatus(), a.createdAt(), a.resolvedAt())).toList();
    }

    public FraudAlert alert(Session s, long id) {
        x.sessions().require(s, Role.ANALYST);
        return x.db().read(c -> x.fraud().alert(c, id)).orElseThrow(() -> new InvalidTransactionException("This alert does not exist."));
    }

    public List<InvestigationRecord> steps(Session s, long alertId) {
        x.sessions().require(s, Role.ANALYST);
        return x.db().read(c -> x.fraud().steps(c, alertId));
    }

    public CustomerPattern pattern(Session s, long customerId) {
        x.sessions().require(s, Role.ANALYST);
        return x.db().read(c -> {
            String own = " FROM transactions t JOIN accounts a ON a.id = t.sender_account_id WHERE a.customer_id = ? AND t.status = 'APPROVED'";
            String alerts = "SELECT COUNT(*) FROM fraud_alerts f JOIN transactions t ON t.id = f.transaction_id JOIN accounts a ON a.id = t.sender_account_id WHERE a.customer_id = ?";
            return new CustomerPattern(x.analytics().count(c, "SELECT COUNT(*)" + own, customerId), x.analytics().sum(c, "SELECT ROUND(COALESCE(AVG(t.amount), 0), 2)" + own, customerId),
                    x.analytics().sum(c, "SELECT COALESCE(MAX(t.amount), 0)" + own, customerId), x.analytics().customerLocations(c, customerId), x.analytics().customerHours(c, customerId),
                    x.analytics().count(c, alerts, customerId), x.analytics().count(c, alerts + " AND COALESCE(f.outcome, f.status) = 'CONFIRMED_FRAUD'", customerId));
        });
    }

    // ---- workflow

    public void take(Session s, long alertId) { step(s, alertId, AlertStatus.ASSIGNED, "ASSIGNED", null); }
    public void start(Session s, long alertId) { step(s, alertId, AlertStatus.UNDER_INVESTIGATION, "INVESTIGATION_STARTED", null); }
    public void resolve(Session s, long alertId, String note) { step(s, alertId, AlertStatus.RESOLVED, "RESOLVED", note); }

    public void conclude(Session s, long alertId, boolean fraud, String note) {
        step(s, alertId, fraud ? AlertStatus.CONFIRMED_FRAUD : AlertStatus.FALSE_POSITIVE, fraud ? "CONFIRMED_FRAUD" : "FALSE_POSITIVE", Validator.text(note, "Note", 5, 1000));
    }

    private void step(Session s, long alertId, AlertStatus to, String action, String note) {
        x.sessions().require(s, Role.ANALYST);
        List<Long> informed = x.db().inTransaction(c -> {
            Instant now = x.now();
            FraudAlert a = x.fraud().lockAlert(c, alertId);
            if (to != AlertStatus.ASSIGNED && (a.assignedTo() == null || a.assignedTo() != s.userId())) throw new AuthorizationException("This alert is not assigned to you" + (a.analystName() == null ? "." : ", but to " + a.analystName() + "."));
            boolean concluded = to == AlertStatus.CONFIRMED_FRAUD || to == AlertStatus.FALSE_POSITIVE;
            if (concluded && a.transactionStatus() == TransactionStatus.PENDING_REVIEW) throw new InvalidTransactionException("Approve or reject the transaction first.");
            x.fraud().updateAlert(c, a, to, concluded ? to : a.outcome(), to == AlertStatus.ASSIGNED ? (Long) s.userId() : a.assignedTo(), now);
            x.fraud().addStep(c, alertId, s.userId(), action, note == null || note.isBlank() ? null : note.strip(), now);
            x.system().audit(c, s, "INVESTIGATION_" + to, "ALERT", alertId, true, a.reference(), now);
            List<Long> users = new ArrayList<>();
            if (concluded) {
                Customer customer = x.users().customer(c, a.customerId()).orElseThrow();
                x.system().notify(c, customer.userId(), "FRAUD", "Investigation finished", "The check of " + a.reference() + " is finished. Result: " + (to == AlertStatus.CONFIRMED_FRAUD ? "fraud confirmed. The bank will contact you." : "no fraud. Thank you for your patience."), now);
                users.add(customer.userId());
                if (to == AlertStatus.CONFIRMED_FRAUD) for (long admin : x.users().idsWithRole(c, Role.ADMIN)) {
                    x.system().notify(c, admin, "FRAUD", "Fraud confirmed", a.reference() + " of customer " + a.customerCode() + ". Consider freezing the account.", now);
                    users.add(admin);
                }
            }
            return users;
        });
        informed.forEach(x.center()::publish);
    }

    public void addNote(Session s, long alertId, String noteInput) {
        x.sessions().require(s, Role.ANALYST);
        String note = Validator.text(noteInput, "Note", 5, 1000);
        x.db().inTransaction(c -> {
            FraudAlert a = x.fraud().lockAlert(c, alertId);
            if (a.assignedTo() == null || a.assignedTo() != s.userId()) throw new AuthorizationException("Take the alert before you add notes.");
            if (a.status() == AlertStatus.RESOLVED) throw new InvalidTransactionException("This case is closed.");
            x.fraud().addStep(c, alertId, s.userId(), "NOTE", note, x.now());
            x.system().audit(c, s, "INVESTIGATION_NOTE", "ALERT", alertId, true, a.reference(), x.now());
            return null;
        });
    }

    /** The customer reports an own transaction. The alert keeps the score of the engine. */
    public void report(Session s, String referenceInput, String reasonInput) {
        x.sessions().require(s, Role.CUSTOMER);
        String reference = Validator.text(referenceInput, "Transaction", 30);
        String reason = Validator.text(reasonInput, "What happened", 10, 1000);
        x.db().inTransaction(c -> {
            Instant now = x.now();
            Transaction t = x.transactions().findByReference(c, reference).orElseThrow(() -> new InvalidTransactionException("No transaction has this reference."));
            long account = t.senderId() != null ? t.senderId() : t.receiverId();
            x.sessions().requireOwner(s, x.accounts().find(c, account).orElseThrow().customerId());
            x.transactions().lock(c, t.id());
            if (x.fraud().alertOf(c, t.id()).isPresent()) throw new ValidationException("The bank already checks this transaction.");
            long alert = x.fraud().addAlert(c, t.id(), "CUSTOMER_REPORT", t.riskScore() == null ? 0 : t.riskScore(), t.riskCategory() == null ? RiskCategory.LOW : t.riskCategory(), now);
            x.system().addComplaint(c, s.customerId(), t.id(), "SUSPICIOUS_TRANSACTION", "Suspicious transaction " + reference, reason, now);
            x.system().audit(c, s, "SUSPICIOUS_TRANSACTION_REPORTED", "ALERT", alert, true, reference, now);
            x.system().notify(c, s.userId(), "FRAUD", "Report received", "Thank you. An analyst will check " + reference + ".", now);
            for (long analyst : x.users().idsWithRole(c, Role.ANALYST)) x.system().notify(c, analyst, "FRAUD", "Customer report", "A customer reported " + reference + " over " + Money.format(t.amount()) + ".", now);
            return null;
        });
        x.center().publish(s.userId());
        x.db().read(c -> x.users().idsWithRole(c, Role.ANALYST)).forEach(x.center()::publish);
    }

    // ---- rules

    /** Current borders of the risk categories, for the risk scale on the screen. */
    public RiskThresholds thresholds(Session s) {
        x.sessions().require(s, Role.ANALYST, Role.ADMIN);
        return x.db().read(c -> x.settings(c).risk());
    }

    public List<RuleConfig> rules(Session s) {
        x.sessions().require(s, Role.ANALYST);
        return x.db().read(x.fraud()::rules);
    }

    public List<RulePerformance> performance(Session s, LocalDate from, LocalDate to) {
        x.sessions().require(s, Role.ANALYST);
        return x.db().read(c -> x.fraud().performance(c, Dates.startOfDay(from), Dates.startOfDay(to.plusDays(1))));
    }

    public void updateRule(Session s, String id, int weight, BigDecimal threshold, int windowMinutes, boolean enabled) {
        x.sessions().require(s, Role.ANALYST);
        if (weight < 0 || weight > 100) throw new ValidationException("The weight must be between 0 and 100.");
        if (threshold == null || threshold.signum() < 0 || threshold.compareTo(new BigDecimal(10_000_000)) > 0 || threshold.stripTrailingZeros().scale() > 2) throw new ValidationException("The threshold must be between 0 and 10000000, with at most two decimals.");
        if (windowMinutes < 0 || windowMinutes > 525_600) throw new ValidationException("The time window must be between 0 and 525600 minutes (one year).");
        x.db().inTransaction(c -> {
            RuleConfig old = x.fraud().rules(c).stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow(() -> new ValidationException("This rule does not exist."));
            if (old.windowMinutes() > 0 && windowMinutes == 0) throw new ValidationException("This rule needs a time window of at least 1 minute.");
            x.fraud().updateRule(c, id, weight, threshold, windowMinutes, enabled, x.now());
            x.system().audit(c, s, "FRAUD_RULE_CHANGED", "RULE", id, true, "Weight " + old.weight() + " to " + weight + ", threshold " + old.threshold().stripTrailingZeros().toPlainString() + " to " + threshold.stripTrailingZeros().toPlainString()
                    + ", window " + old.windowMinutes() + " to " + windowMinutes + ", " + (enabled ? "on" : "off"), x.now());
            return null;
        });
    }
}
