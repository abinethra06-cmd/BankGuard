package com.bankguard.service;

import com.bankguard.config.Database;
import com.bankguard.exception.InvalidAccountException;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.Complaint;
import com.bankguard.model.Customer;
import com.bankguard.model.Notification;
import com.bankguard.model.Role;
import com.bankguard.model.UnlockRequest;
import com.bankguard.model.User;
import com.bankguard.security.LockPolicy;
import com.bankguard.security.Masking;
import com.bankguard.security.Session;
import com.bankguard.util.Text;
import com.bankguard.validation.Validator;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Profile, notifications, complaints and unlock requests. */
public final class SupportService {
    public static final List<String> COMPLAINT_TYPES = List.of("SERVICE", "TRANSACTION", "ACCOUNT", "TECHNICAL", "OTHER");
    private final ServiceContext x;
    private final AccountService accounts;

    public SupportService(ServiceContext x, AccountService accounts) {
        this.x = x;
        this.accounts = accounts;
    }

    // ---- profile

    public Customer profile(Session s) {
        x.sessions().require(s, Role.CUSTOMER);
        return x.db().read(c -> x.users().customer(c, s.customerId())).orElseThrow();
    }

    public void updateProfile(Session s, String phoneInput, String addressInput, String cityInput) {
        x.sessions().require(s, Role.CUSTOMER);
        String phone = Validator.phone(phoneInput);
        String address = Validator.text(addressInput, "Address", 5, 250);
        String city = Validator.text(cityInput, "City", 2, 80);
        x.db().inTransaction(c -> {
            try {
                x.users().updateProfile(c, s.customerId(), phone, address, city, x.now());
            } catch (SQLException e) {
                if (Database.isDuplicate(e)) throw new ValidationException("This phone number belongs to another customer.");
                throw e;
            }
            x.system().audit(c, s, "PROFILE_UPDATED", "CUSTOMER", s.customerId(), true, null, x.now());
            return null;
        });
    }

    // ---- notifications

    public List<Notification> notifications(Session s, String category, boolean onlyUnread) {
        x.sessions().require(s, Role.values());
        return x.db().read(c -> x.system().notifications(c, s.userId(), category, onlyUnread, 300));
    }

    public long unread(Session s) {
        x.sessions().require(s, Role.values());
        return x.db().read(c -> x.system().unread(c, s.userId()));
    }

    public void markRead(Session s, long id) {
        x.sessions().require(s, Role.values());
        x.db().inTransaction(c -> { x.system().markRead(c, s.userId(), id); return null; });
        x.center().publish(s.userId());
    }

    public void markAllRead(Session s) {
        x.sessions().require(s, Role.values());
        x.db().inTransaction(c -> { x.system().markAllRead(c, s.userId()); return null; });
        x.center().publish(s.userId());
    }

    // ---- complaints

    public void complain(Session s, String category, String subjectInput, String messageInput) {
        x.sessions().require(s, Role.CUSTOMER);
        if (!COMPLAINT_TYPES.contains(category)) throw new ValidationException("Choose a category.");
        String subject = Validator.text(subjectInput, "Subject", 5, 120);
        String message = Validator.text(messageInput, "Message", 10, 1000);
        x.db().inTransaction(c -> {
            long id = x.system().addComplaint(c, s.customerId(), null, category, subject, message, x.now());
            x.system().audit(c, s, "COMPLAINT_CREATED", "COMPLAINT", id, true, null, x.now());
            for (long admin : x.users().idsWithRole(c, Role.ADMIN)) x.system().notify(c, admin, "SUPPORT", "New complaint", subject, x.now());
            return null;
        });
        accounts.informAdmins();
    }

    public List<Complaint> myComplaints(Session s) {
        x.sessions().require(s, Role.CUSTOMER);
        return x.db().read(c -> x.system().complaints(c, s.customerId(), null, null));
    }

    public List<Complaint> complaints(Session s, String status, String text) {
        x.sessions().require(s, Role.ADMIN);
        return x.db().read(c -> x.system().complaints(c, null, status, text));
    }

    public void answer(Session s, long id, boolean resolved, String responseInput) {
        x.sessions().require(s, Role.ADMIN);
        String response = Validator.text(responseInput, "Answer", 5, 1000);
        long user = x.db().inTransaction(c -> {
            Complaint q = x.system().complaint(c, id).orElseThrow(() -> new ValidationException("This complaint does not exist."));
            if (q.status().equals("RESOLVED")) throw new ValidationException("This complaint is already resolved.");
            x.system().answerComplaint(c, id, resolved ? "RESOLVED" : "IN_PROGRESS", response, s.userId(), x.now());
            x.system().audit(c, s, resolved ? "COMPLAINT_RESOLVED" : "COMPLAINT_ANSWERED", "COMPLAINT", id, true, null, x.now());
            x.system().notify(c, q.userId(), "SUPPORT", resolved ? "Complaint resolved" : "Answer to your complaint", q.subject() + ": " + response, x.now());
            return q.userId();
        });
        x.center().publish(user);
    }

    // ---- unlock requests

    /** For a locked login. The answer is always the same, so nobody can test which emails exist. */
    public void requestLoginUnlock(String emailInput, String reasonInput) {
        String email = Validator.email(emailInput);
        String reason = Validator.text(reasonInput, "Reason", 10, 500);
        x.db().inTransaction(c -> {
            Instant now = x.now();
            Optional<User> u = x.users().findByEmail(c, email).filter(f -> LockPolicy.isLocked(f.lockedUntil(), now));
            if (u.isEmpty() || x.system().hasOpenUnlock(c, u.get().id(), null)) return null;
            long id = x.system().addUnlock(c, u.get().id(), null, "LOGIN", reason, now);
            x.system().audit(c, u.get().id(), u.get().role().name(), "UNLOCK_REQUESTED", "UNLOCK_REQUEST", id, true, "Login", now);
            for (long admin : x.users().idsWithRole(c, Role.ADMIN)) x.system().notify(c, admin, "SUPPORT", "Unlock request", "A locked login waits for your decision.", now);
            return null;
        });
        accounts.informAdmins();
    }

    public void requestAccountUnlock(Session s, long accountId, String reasonInput) {
        x.sessions().require(s, Role.CUSTOMER);
        String reason = Validator.text(reasonInput, "Reason", 10, 500);
        x.db().inTransaction(c -> {
            Account a = x.accounts().find(c, accountId).orElseThrow(() -> new InvalidAccountException("This account does not exist."));
            x.sessions().requireOwner(s, a.customerId());
            x.accounts().lock(c, accountId);
            if (a.status() != AccountStatus.FROZEN) throw new ValidationException("Only a frozen account needs an unlock request.");
            if (x.system().hasOpenUnlock(c, s.userId(), accountId)) throw new ValidationException("You already sent a request for this account.");
            long id = x.system().addUnlock(c, s.userId(), accountId, "ACCOUNT", reason, x.now());
            x.system().audit(c, s, "UNLOCK_REQUESTED", "UNLOCK_REQUEST", id, true, Masking.account(a.number()), x.now());
            for (long admin : x.users().idsWithRole(c, Role.ADMIN)) x.system().notify(c, admin, "SUPPORT", "Unlock request", "A frozen account waits for your decision.", x.now());
            return null;
        });
        accounts.informAdmins();
    }

    public List<UnlockRequest> unlockRequests(Session s, String status) {
        x.sessions().require(s, Role.ADMIN, Role.CUSTOMER);
        return x.db().read(c -> x.system().unlocks(c, status, s.role() == Role.CUSTOMER ? s.userId() : null));
    }

    public void decideUnlock(Session s, long id, boolean approve) {
        x.sessions().require(s, Role.ADMIN);
        long user = x.db().inTransaction(c -> {
            Instant now = x.now();
            UnlockRequest q = x.system().lockUnlock(c, id).orElseThrow(() -> new ValidationException("This request does not exist."));
            if (!q.status().equals("PENDING")) throw new ValidationException("Somebody already decided this request.");
            x.system().decideUnlock(c, id, approve, s.userId(), now);
            if (approve && q.type().equals("LOGIN")) x.users().setAttempts(c, q.userId(), 0, null, now);
            if (approve && q.type().equals("ACCOUNT") && x.accounts().find(c, q.accountId()).orElseThrow().status() == AccountStatus.FROZEN) accounts.change(c, s, q.accountId(), AccountStatus.ACTIVE, null);
            x.system().audit(c, s, approve ? "UNLOCK_APPROVED" : "UNLOCK_REJECTED", "UNLOCK_REQUEST", id, true, Text.label(q.type()), now);
            x.system().notify(c, q.userId(), "ACCOUNT", approve ? "Unlock request approved" : "Unlock request rejected", approve ? "You can use your " + (q.type().equals("LOGIN") ? "login" : "account") + " again." : "The bank could not approve your request. Contact support.", now);
            return q.userId();
        });
        x.center().publish(user);
    }
}
