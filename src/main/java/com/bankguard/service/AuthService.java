package com.bankguard.service;

import com.bankguard.config.Database;
import com.bankguard.dto.RegistrationRequest;
import com.bankguard.exception.AuthenticationException;
import com.bankguard.exception.DatabaseOperationException;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.Customer;
import com.bankguard.model.Role;
import com.bankguard.model.User;
import com.bankguard.repository.UserRepository;
import com.bankguard.security.LockPolicy;
import com.bankguard.security.Session;
import com.bankguard.util.Dates;
import com.bankguard.validation.Validator;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Registration, login, logout, password and PIN. */
public final class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String WRONG_LOGIN = "The email or password is wrong.";
    private final ServiceContext x;
    private final AccountService accounts;
    private final String dummyHash;

    public AuthService(ServiceContext x, AccountService accounts) {
        this.x = x;
        this.accounts = accounts;
        this.dummyHash = x.hasher().hash("no real password".toCharArray());
    }

    /** Creates login, customer and first account together. Returns the new customer. */
    public Customer register(RegistrationRequest q) {
        Validator.registration(q, Dates.date(x.now()));
        String email = Validator.email(q.email());
        String phone = Validator.phone(q.phone());
        String passwordHash = x.hasher().hash(q.password());
        String pinHash = x.hasher().hash(q.pin());
        Customer customer = x.db().inTransaction(c -> {
            Instant now = x.now();
            if (x.users().findByEmail(c, email).isPresent()) throw new ValidationException("An account with this email already exists. Log in instead.");
            long customerId;
            long userId;
            try {
                userId = x.users().insertUser(c, Role.CUSTOMER, Validator.name(q.fullName()), email, passwordHash, now);
                customerId = x.users().insertCustomer(c, userId, q, phone, pinHash, now);
            } catch (SQLException e) {
                if (Database.isDuplicate(e)) throw new ValidationException("This email or phone number is already registered.");
                throw e;
            }
            x.system().audit(c, userId, Role.CUSTOMER.name(), "REGISTRATION", "CUSTOMER", customerId, true, null, now);
            accounts.apply(c, customerId, userId, q.accountType(), now);
            return x.users().customer(c, customerId).orElseThrow();
        });
        accounts.informAdmins();
        return customer;
    }

    public Session login(String emailInput, char[] password, String device) {
        String email = emailInput == null ? "" : emailInput.strip().toLowerCase();
        if (email.isEmpty() || password == null || password.length == 0) throw new ValidationException("Enter your email and password.");
        Optional<User> found = x.db().read(c -> x.users().findByEmail(c, email));
        if (found.isEmpty()) {
            x.hasher().verify(password, dummyHash);   // takes as long as a real check, so nobody can find out which emails exist
            x.db().inTransaction(c -> { x.system().audit(c, null, "LOGIN", "USER", null, false, "Unknown email", x.now()); return null; });
            throw new AuthenticationException(WRONG_LOGIN);
        }
        User user = found.get();
        if (LockPolicy.isLocked(user.lockedUntil(), x.now())) throw locked(user.lockedUntil());
        boolean correct = x.hasher().verify(password, user.passwordHash());
        // The failure must be saved, so the transaction returns a result instead of throwing.
        Object result = x.db().inTransaction(c -> correct ? success(c, user.id(), device) : failure(c, user.id(), device));
        if (result instanceof AuthenticationException e) {
            x.center().publish(user.id());
            throw e;
        }
        return (Session) result;
    }

    private Object success(Connection c, long userId, String device) throws SQLException {
        Instant now = x.now();
        User u = x.users().lock(c, userId);
        if (LockPolicy.isLocked(u.lockedUntil(), now)) return locked(u.lockedUntil());
        if (!u.active()) {
            x.system().audit(c, userId, u.role().name(), "LOGIN", "USER", userId, false, "The login is deactivated", now);
            return new AuthenticationException("This login is deactivated. Contact the bank.");
        }
        x.users().loggedIn(c, userId, now);
        x.users().addLoginAttempt(c, userId, true, device, now);
        Long customerId = u.role() == Role.CUSTOMER ? x.users().customerByUser(c, userId).orElseThrow().id() : null;
        if (customerId != null) x.users().seeDevice(c, customerId, device, now);
        x.system().audit(c, userId, u.role().name(), "LOGIN", "USER", userId, true, "Simulated device: " + device, now);
        x.sessions().setTimeout(x.settings(c).sessionTimeout());
        return x.sessions().open(u, customerId, device);
    }

    private AuthenticationException failure(Connection c, long userId, String device) throws SQLException {
        Instant now = x.now();
        User u = x.users().lock(c, userId);
        if (LockPolicy.isLocked(u.lockedUntil(), now)) return locked(u.lockedUntil());
        LockPolicy policy = x.settings(c).lockPolicy();
        LockPolicy.State state = policy.afterFailure(u.failedAttempts(), u.lockedUntil(), now);
        x.users().setAttempts(c, userId, state.failedAttempts(), state.lockedUntil(), now);
        x.users().addLoginAttempt(c, userId, false, device, now);
        x.system().audit(c, userId, u.role().name(), "LOGIN", "USER", userId, false, "Wrong password, attempt " + state.failedAttempts(), now);
        if (state.lockedUntil() == null) return new AuthenticationException(WRONG_LOGIN);
        x.system().audit(c, userId, u.role().name(), "LOGIN_LOCKED", "USER", userId, true, null, now);
        x.system().notify(c, userId, "SECURITY", "Login locked", "Your login was locked until " + Dates.format(state.lockedUntil()) + " after " + state.failedAttempts() + " wrong passwords.", now);
        return locked(state.lockedUntil());
    }

    private static AuthenticationException locked(Instant until) {
        return new AuthenticationException("Too many wrong passwords. The login is locked until " + Dates.format(until) + ". You can wait or send an unlock request.");
    }

    public void logout(Session s, String reason) {
        x.sessions().close(s);
        try {
            x.db().inTransaction(c -> { x.system().audit(c, s, "LOGOUT", "USER", s.userId(), true, reason, x.now()); return null; });
        } catch (DatabaseOperationException e) {
            log.warn("The logout could not be written to the audit log");   // The session is closed in any case.
        }
    }

    public void changePassword(Session s, char[] current, char[] next, char[] confirmation) {
        x.sessions().require(s, Role.values());
        Validator.password(next, confirmation);
        if (Arrays.equals(current, next)) throw new ValidationException("The new password must differ from the current one.");
        User u = x.db().read(c -> x.users().findById(c, s.userId())).orElseThrow();
        if (!x.hasher().verify(current, u.passwordHash())) {
            x.db().inTransaction(c -> { x.system().audit(c, s, "PASSWORD_CHANGE", "USER", s.userId(), false, "Wrong current password", x.now()); return null; });
            throw new AuthenticationException("The current password is wrong.");
        }
        String hash = x.hasher().hash(next);
        x.db().inTransaction(c -> {
            x.users().setPassword(c, s.userId(), hash, x.now());
            x.system().audit(c, s, "PASSWORD_CHANGE", "USER", s.userId(), true, null, x.now());
            x.system().notify(c, s.userId(), "SECURITY", "Password changed", "Your password was changed. If this was not you, contact the bank.", x.now());
            return null;
        });
        x.center().publish(s.userId());
    }

    /** Needs the password, so a person at an open computer cannot simply set a new PIN. */
    public void changePin(Session s, char[] password, char[] next, char[] confirmation) {
        x.sessions().require(s, Role.CUSTOMER);
        Validator.pin(next);
        if (!Arrays.equals(next, confirmation)) throw new ValidationException("The two PINs are not the same.");
        User u = x.db().read(c -> x.users().findById(c, s.userId())).orElseThrow();
        if (!x.hasher().verify(password, u.passwordHash())) {
            x.db().inTransaction(c -> { x.system().audit(c, s, "PIN_CHANGE", "CUSTOMER", s.customerId(), false, "Wrong password", x.now()); return null; });
            throw new AuthenticationException("The password is wrong.");
        }
        String hash = x.hasher().hash(next);
        x.db().inTransaction(c -> {
            x.users().setPin(c, s.customerId(), hash, x.now());
            x.system().audit(c, s, "PIN_CHANGE", "CUSTOMER", s.customerId(), true, null, x.now());
            x.system().notify(c, s.userId(), "SECURITY", "Transaction PIN changed", "Your transaction PIN was changed.", x.now());
            return null;
        });
        x.center().publish(s.userId());
    }

    /** Checks the transaction PIN. Wrong entries are counted and lock the PIN, like the login. */
    void verifyPin(Session s, char[] pin) {
        if (pin == null || pin.length == 0) throw new ValidationException("Enter your transaction PIN.");
        UserRepository.Pin stored = x.db().read(c -> x.users().pin(c, s.customerId(), false));
        if (LockPolicy.isLocked(stored.lockedUntil(), x.now())) throw new AuthenticationException("The transaction PIN is locked until " + Dates.format(stored.lockedUntil()) + ".");
        boolean correct = x.hasher().verify(pin, stored.hash());
        if (correct && stored.failedAttempts() == 0) return;
        AuthenticationException problem = x.db().inTransaction(c -> {
            Instant now = x.now();
            UserRepository.Pin p = x.users().pin(c, s.customerId(), true);
            if (LockPolicy.isLocked(p.lockedUntil(), now)) return new AuthenticationException("The transaction PIN is locked until " + Dates.format(p.lockedUntil()) + ".");
            if (correct) {
                x.users().setPinAttempts(c, s.customerId(), 0, null, now);
                return null;
            }
            LockPolicy policy = x.settings(c).lockPolicy();
            LockPolicy.State state = policy.afterFailure(p.failedAttempts(), p.lockedUntil(), now);
            x.users().setPinAttempts(c, s.customerId(), state.failedAttempts(), state.lockedUntil(), now);
            x.system().audit(c, s, "PIN_CHECK", "CUSTOMER", s.customerId(), false, "Wrong transaction PIN, attempt " + state.failedAttempts(), now);
            if (state.lockedUntil() == null) return new AuthenticationException("The transaction PIN is wrong. " + (policy.maxAttempts() - state.failedAttempts()) + " attempts left.");
            x.system().notify(c, s.userId(), "SECURITY", "Transaction PIN locked", "Your PIN was locked until " + Dates.format(state.lockedUntil()) + ".", now);
            return new AuthenticationException("The transaction PIN is wrong and now locked until " + Dates.format(state.lockedUntil()) + ".");
        });
        if (problem != null) throw problem;
    }
}
