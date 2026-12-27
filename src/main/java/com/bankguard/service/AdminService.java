package com.bankguard.service;

import com.bankguard.config.SystemSettings;
import com.bankguard.dto.Page;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.Account;
import com.bankguard.model.AuditEntry;
import com.bankguard.model.Customer;
import com.bankguard.model.Role;
import com.bankguard.model.Setting;
import com.bankguard.security.Session;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Customers, system settings and the audit log. Only for administrators. */
public final class AdminService {
    private final ServiceContext x;

    public AdminService(ServiceContext x) { this.x = x; }

    public Page<Customer> customers(Session s, String text, String state, int page, int size) {
        x.sessions().require(s, Role.ADMIN);
        return x.db().read(c -> x.users().search(c, text, state, x.now(), page, size));
    }

    public List<Account> accountsOf(Session s, long customerId) {
        x.sessions().require(s, Role.ADMIN);
        return x.db().read(c -> x.accounts().ofCustomer(c, customerId));
    }

    public void setLoginActive(Session s, long customerId, boolean active) {
        x.sessions().require(s, Role.ADMIN);
        x.db().inTransaction(c -> {
            Customer q = x.users().customer(c, customerId).orElseThrow(() -> new ValidationException("This customer does not exist."));
            x.users().setActive(c, q.userId(), active, x.now());
            x.system().audit(c, s, active ? "LOGIN_ACTIVATED" : "LOGIN_DEACTIVATED", "CUSTOMER", customerId, true, q.code(), x.now());
            return null;
        });
    }

    public List<Setting> settings(Session s) {
        x.sessions().require(s, Role.ADMIN);
        return x.db().read(x.system()::settings);
    }

    /** Saves several settings together. The risk borders are checked as a group. */
    public void updateSettings(Session s, Map<String, BigDecimal> changes) {
        x.sessions().require(s, Role.ADMIN);
        SystemSettings after = x.db().inTransaction(c -> {
            for (Setting old : x.system().settings(c)) {
                BigDecimal v = changes.get(old.key());
                if (v == null || v.compareTo(old.value()) == 0) continue;
                if (v.compareTo(old.min()) < 0 || v.compareTo(old.max()) > 0) throw new ValidationException(old.label() + ": enter a value from " + plain(old.min()) + " to " + plain(old.max()) + ".");
                if (!old.category().equals("LIMITS") && v.stripTrailingZeros().scale() > 0) throw new ValidationException(old.label() + ": enter a whole number.");
                x.system().updateSetting(c, old.key(), v, x.now());
                x.system().audit(c, s, "SETTING_CHANGED", "SETTING", old.key(), true, plain(old.value()) + " to " + plain(v), x.now());
            }
            SystemSettings now = x.settings(c);
            now.risk();   // throws and rolls back if the borders do not rise
            return now;
        });
        x.sessions().setTimeout(after.sessionTimeout());
    }

    private static String plain(BigDecimal v) { return v.stripTrailingZeros().toPlainString(); }

    public Page<AuditEntry> auditLog(Session s, String text, String role, String result, LocalDate from, LocalDate to, int page, int size) {
        x.sessions().require(s, Role.ADMIN);
        return x.db().read(c -> x.system().auditLog(c, text, role, result, from, to, page, size));
    }
}
