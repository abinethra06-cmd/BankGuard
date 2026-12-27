package com.bankguard.service;

import com.bankguard.dto.Page;
import com.bankguard.exception.InvalidAccountException;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.AccountType;
import com.bankguard.model.Beneficiary;
import com.bankguard.model.Role;
import com.bankguard.security.Masking;
import com.bankguard.security.Session;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.validation.Validator;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

/** Bank accounts: application, approval, freezing, minimum balance. */
public final class AccountService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final ServiceContext x;

    public AccountService(ServiceContext x) { this.x = x; }

    /** Adds a PENDING account inside the caller's transaction. */
    void apply(Connection c, long customerId, long userId, AccountType type, Instant now) throws SQLException {
        String number;
        do { number = "5010" + String.format("%08d", RANDOM.nextInt(100_000_000)); } while (x.accounts().numberExists(c, number));
        long id = x.accounts().insert(c, customerId, number, type, x.settings(c).minimumBalance(type), now);
        x.system().audit(c, userId, Role.CUSTOMER.name(), "ACCOUNT_APPLICATION", "ACCOUNT", id, true, Text.label(type) + " account", now);
        x.system().notify(c, userId, "ACCOUNT", "Application received", "Your " + type.name().toLowerCase() + " account " + Masking.account(number) + " waits for approval by the bank.", now);
        for (long admin : x.users().idsWithRole(c, Role.ADMIN)) x.system().notify(c, admin, "ACCOUNT", "New account application", "A " + type.name().toLowerCase() + " account waits for your approval.", now);
    }

    void informAdmins() { x.db().read(c -> x.users().idsWithRole(c, Role.ADMIN)).forEach(x.center()::publish); }

    public void openAccount(Session s, AccountType type) {
        x.sessions().require(s, Role.CUSTOMER);
        x.db().inTransaction(c -> {
            // The customer row lock stops two applications at the same moment.
            x.users().pin(c, s.customerId(), true);
            if (x.accounts().ofCustomer(c, s.customerId()).stream().anyMatch(a -> a.status() == AccountStatus.PENDING)) throw new ValidationException("You already have an account that waits for approval.");
            apply(c, s.customerId(), s.userId(), type, x.now());
            return null;
        });
        x.center().publish(s.userId());
        informAdmins();
    }

    public List<Account> myAccounts(Session s) {
        x.sessions().require(s, Role.CUSTOMER);
        return x.db().read(c -> x.accounts().ofCustomer(c, s.customerId()));
    }

    public Page<Account> search(Session s, String text, AccountStatus status, AccountType type, int page, int size) {
        x.sessions().require(s, Role.ADMIN);
        return x.db().read(c -> x.accounts().search(c, text, status, type, page, size));
    }

    /** Approve, reject, freeze, unfreeze, activate or deactivate. AccountStatus knows which steps are possible. */
    public void changeStatus(Session s, long accountId, AccountStatus target, String reasonInput) {
        x.sessions().require(s, Role.ADMIN);
        boolean needsReason = target == AccountStatus.FROZEN || target == AccountStatus.REJECTED || target == AccountStatus.INACTIVE;
        String reason = needsReason ? Validator.text(reasonInput, "Reason", 5, 250) : null;
        long owner = x.db().inTransaction(c -> change(c, s, accountId, target, reason));
        x.center().publish(owner);
    }

    long change(Connection c, Session s, long accountId, AccountStatus target, String reason) throws SQLException {
        Instant now = x.now();
        Account a = x.accounts().lock(c, accountId);
        if (!a.status().canBecome(target)) throw new InvalidAccountException("An account that is " + Text.label(a.status()).toLowerCase() + " cannot become " + Text.label(target).toLowerCase() + ".");
        x.accounts().setStatus(c, accountId, target, reason, now);
        String action = switch (target) {
            case ACTIVE -> a.status() == AccountStatus.PENDING ? "ACCOUNT_APPROVED" : a.status() == AccountStatus.FROZEN ? "ACCOUNT_UNFROZEN" : "ACCOUNT_ACTIVATED";
            case FROZEN -> "ACCOUNT_FROZEN";
            case REJECTED -> "ACCOUNT_REJECTED";
            case INACTIVE -> "ACCOUNT_DEACTIVATED";
            case PENDING -> throw new InvalidAccountException("An account cannot go back to pending.");
        };
        x.system().audit(c, s, action, "ACCOUNT", accountId, true, reason, now);
        x.system().notify(c, a.ownerUserId(), "ACCOUNT", Text.label(action), "Account " + Masking.account(a.number()) + ": " + Text.label(target).toLowerCase() + "." + (reason == null ? "" : " Reason: " + reason), now);
        return a.ownerUserId();
    }

    public void setMinimumBalance(Session s, long accountId, BigDecimal minimum) {
        x.sessions().require(s, Role.ADMIN);
        if (minimum == null || minimum.signum() < 0 || minimum.compareTo(new BigDecimal(1_000_000)) > 0) throw new ValidationException("The minimum balance must be between ₹0 and ₹10,00,000.");
        x.db().inTransaction(c -> {
            Account a = x.accounts().lock(c, accountId);
            x.accounts().setMinimum(c, accountId, minimum, x.now());
            x.system().audit(c, s, "MINIMUM_BALANCE_CHANGED", "ACCOUNT", accountId, true, Money.format(a.minimumBalance()) + " to " + Money.format(minimum), x.now());
            return null;
        });
    }

    // ---- saved receivers

    /** Name for the confirmation step. It is shortened, because the account belongs to another person. */
    public String receiverName(Session s, String numberInput) {
        x.sessions().require(s, Role.CUSTOMER);
        String number = Validator.accountNumber(numberInput);
        Account a = x.db().read(c -> x.accounts().findByNumber(c, number)).filter(r -> r.status() != AccountStatus.REJECTED && r.status() != AccountStatus.PENDING)
                .orElseThrow(() -> new InvalidAccountException("No BankGuard account has this number."));
        return shortName(a.ownerName());
    }

    static String shortName(String name) {
        String[] parts = name.split(" ");
        return parts.length == 1 ? name : parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
    }

    public List<Beneficiary> beneficiaries(Session s, boolean withRemoved) {
        x.sessions().require(s, Role.CUSTOMER);
        return x.db().read(c -> x.accounts().beneficiaries(c, s.customerId(), withRemoved));
    }

    public void addBeneficiary(Session s, String numberInput, String nicknameInput) {
        x.sessions().require(s, Role.CUSTOMER);
        String number = Validator.accountNumber(numberInput);
        String nickname = Validator.text(nicknameInput, "Nickname", 2, 60);
        x.db().inTransaction(c -> {
            x.users().pin(c, s.customerId(), true);   // row lock: no duplicate by a double click
            Account a = x.accounts().findByNumber(c, number).orElseThrow(() -> new InvalidAccountException("No BankGuard account has this number."));
            if (a.customerId() == s.customerId()) throw new InvalidAccountException("This is your own account. You can choose it directly in a transfer.");
            if (a.status() != AccountStatus.ACTIVE) throw new InvalidAccountException("This account cannot receive money at the moment.");
            if (x.accounts().activeBeneficiary(c, s.customerId(), a.id()).isPresent()) throw new ValidationException("This beneficiary is already saved.");
            long id = x.accounts().addBeneficiary(c, s.customerId(), a.id(), nickname, x.now());
            x.system().audit(c, s, "BENEFICIARY_ADDED", "BENEFICIARY", id, true, null, x.now());
            x.system().notify(c, s.userId(), "ACCOUNT", "Beneficiary added", nickname + " (" + Masking.account(number) + ") was added. High transfers to new beneficiaries are checked more strictly.", x.now());
            return null;
        });
        x.center().publish(s.userId());
    }

    public void removeBeneficiary(Session s, long id) {
        x.sessions().require(s, Role.CUSTOMER);
        x.db().inTransaction(c -> {
            Beneficiary b = x.accounts().beneficiary(c, id).orElseThrow(() -> new ValidationException("This beneficiary does not exist."));
            x.sessions().requireOwner(s, b.customerId());
            if (x.accounts().removeBeneficiary(c, id, x.now()) == 0) throw new ValidationException("This beneficiary was already removed.");
            x.system().audit(c, s, "BENEFICIARY_REMOVED", "BENEFICIARY", id, true, null, x.now());
            return null;
        });
    }
}
