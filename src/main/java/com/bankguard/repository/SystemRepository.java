package com.bankguard.repository;

import com.bankguard.dto.Page;
import com.bankguard.model.AuditEntry;
import com.bankguard.model.Complaint;
import com.bankguard.model.Notification;
import com.bankguard.model.Setting;
import com.bankguard.model.UnlockRequest;
import com.bankguard.security.Session;
import com.bankguard.util.Dates;
import com.bankguard.util.Text;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Settings, notifications, the audit log, complaints and unlock requests. */
public final class SystemRepository {
    private static final String COMPLAINT = "SELECT x.*, u.full_name, u.id AS user_id, t.reference FROM customer_complaints x JOIN customers c ON c.id = x.customer_id JOIN users u ON u.id = c.user_id LEFT JOIN transactions t ON t.id = x.transaction_id ";
    private static final String UNLOCK = "SELECT x.*, u.full_name, u.email, a.account_number FROM account_unlock_requests x JOIN users u ON u.id = x.user_id LEFT JOIN accounts a ON a.id = x.account_id ";
    private static final String AUDIT_FROM = "FROM audit_logs l LEFT JOIN users u ON u.id = l.user_id ";

    // ---- settings

    public List<Setting> settings(Connection c) throws SQLException {
        return Sql.list(c, r -> new Setting(r.getString("setting_key"), new BigDecimal(r.getString("setting_value")), r.getString("label"), r.getString("category"), r.getBigDecimal("min_value"), r.getBigDecimal("max_value")),
                "SELECT * FROM system_settings ORDER BY sort_order");
    }

    public void updateSetting(Connection c, String key, BigDecimal value, Instant now) throws SQLException {
        Sql.update(c, "UPDATE system_settings SET setting_value = ?, updated_at = ? WHERE setting_key = ?", value.toPlainString(), now, key);
    }

    // ---- notifications

    public void notify(Connection c, long userId, String category, String title, String message, Instant now) throws SQLException {
        Sql.update(c, "INSERT INTO notifications (user_id, category, title, message, created_at) VALUES (?,?,?,?,?)", userId, category, title, Text.cut(message, 500), now);
    }

    public List<Notification> notifications(Connection c, long userId, String category, boolean onlyUnread, int limit) throws SQLException {
        return Sql.list(c, r -> new Notification(r.getLong("id"), userId, r.getString("category"), r.getString("title"), r.getString("message"), r.getBoolean("is_read"), Sql.instant(r, "created_at")),
                "SELECT * FROM notifications WHERE user_id = ? AND (? IS NULL OR category = ?) AND (NOT ? OR NOT is_read) ORDER BY id DESC LIMIT ?", userId, category, category, onlyUnread, limit);
    }

    public long unread(Connection c, long userId) throws SQLException { return Sql.number(c, "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND NOT is_read", userId); }
    public void markRead(Connection c, long userId, long id) throws SQLException { Sql.update(c, "UPDATE notifications SET is_read = TRUE WHERE id = ? AND user_id = ?", id, userId); }
    public void markAllRead(Connection c, long userId) throws SQLException { Sql.update(c, "UPDATE notifications SET is_read = TRUE WHERE user_id = ? AND NOT is_read", userId); }

    // ---- audit log: add and read, nothing else

    /** @param s null for events before a login */
    public void audit(Connection c, Session s, String action, String entityType, Object entityId, boolean success, String details, Instant now) throws SQLException {
        audit(c, s == null ? null : s.userId(), s == null ? null : s.role().name(), action, entityType, entityId, success, details, now);
    }

    public void audit(Connection c, Long userId, String role, String action, String entityType, Object entityId, boolean success, String details, Instant now) throws SQLException {
        Sql.update(c, "INSERT INTO audit_logs (user_id, user_role, action, entity_type, entity_id, result, details, created_at) VALUES (?,?,?,?,?,?,?,?)",
                userId, role, action, entityType, entityId == null ? null : entityId.toString(), success ? "SUCCESS" : "FAILURE", Text.cut(details, 500), now);
    }

    private static AuditEntry audit(ResultSet r) throws SQLException {
        return new AuditEntry(r.getLong("id"), Sql.longOrNull(r, "user_id"), r.getString("full_name"), r.getString("user_role"), r.getString("action"), r.getString("entity_type"), r.getString("entity_id"),
                r.getString("result"), r.getString("details"), Sql.instant(r, "created_at"));
    }

    public Page<AuditEntry> auditLog(Connection c, String text, String role, String result, LocalDate from, LocalDate to, int page, int size) throws SQLException {
        String where = "WHERE CONCAT_WS(' ', l.action, l.details, l.entity_type, l.entity_id, u.full_name) LIKE ? ESCAPE '!' AND (? IS NULL OR l.user_role = ?) AND (? IS NULL OR l.result = ?) "
                + "AND (? IS NULL OR l.created_at >= ?) AND (? IS NULL OR l.created_at < ?) ";
        Instant a = from == null ? null : Dates.startOfDay(from);
        Instant b = to == null ? null : Dates.startOfDay(to.plusDays(1));
        String like = Text.like(text == null ? "" : text);
        long total = Sql.number(c, "SELECT COUNT(*) " + AUDIT_FROM + where, like, role, role, result, result, a, a, b, b);
        return new Page<>(Sql.list(c, SystemRepository::audit, "SELECT l.*, u.full_name " + AUDIT_FROM + where + "ORDER BY l.id DESC LIMIT ? OFFSET ?", like, role, role, result, result, a, a, b, b, size, page * size), total, page, size);
    }

    // ---- complaints

    private static Complaint complaint(ResultSet r) throws SQLException {
        return new Complaint(r.getLong("id"), r.getLong("customer_id"), r.getLong("user_id"), r.getString("full_name"), r.getString("reference"), r.getString("category"), r.getString("subject"), r.getString("message"),
                r.getString("status"), r.getString("response"), Sql.instant(r, "created_at"), Sql.instant(r, "updated_at"));
    }

    public long addComplaint(Connection c, long customerId, Long transactionId, String category, String subject, String message, Instant now) throws SQLException {
        return Sql.insert(c, "INSERT INTO customer_complaints (customer_id, transaction_id, category, subject, message, created_at, updated_at) VALUES (?,?,?,?,?,?,?)", customerId, transactionId, category, subject, message, now, now);
    }

    public List<Complaint> complaints(Connection c, Long customerId, String status, String text) throws SQLException {
        return Sql.list(c, SystemRepository::complaint, COMPLAINT + "WHERE (? IS NULL OR x.customer_id = ?) AND (? IS NULL OR x.status = ?) AND CONCAT_WS(' ', u.full_name, x.subject, x.message, t.reference) LIKE ? ESCAPE '!' ORDER BY x.id DESC LIMIT 500",
                customerId, customerId, status, status, Text.like(text == null ? "" : text));
    }

    public Optional<Complaint> complaint(Connection c, long id) throws SQLException { return Sql.one(c, SystemRepository::complaint, COMPLAINT + "WHERE x.id = ? FOR UPDATE OF x", id); }

    public void answerComplaint(Connection c, long id, String status, String response, long adminId, Instant now) throws SQLException {
        Sql.update(c, "UPDATE customer_complaints SET status = ?, response = ?, handled_by = ?, updated_at = ? WHERE id = ?", status, response, adminId, now, id);
    }

    // ---- unlock requests

    private static UnlockRequest unlock(ResultSet r) throws SQLException {
        return new UnlockRequest(r.getLong("id"), r.getLong("user_id"), r.getString("full_name"), r.getString("email"), Sql.longOrNull(r, "account_id"), r.getString("account_number"), r.getString("request_type"),
                r.getString("reason"), r.getString("status"), Sql.instant(r, "created_at"));
    }

    public boolean hasOpenUnlock(Connection c, long userId, Long accountId) throws SQLException {
        return Sql.number(c, "SELECT COUNT(*) FROM account_unlock_requests WHERE user_id = ? AND account_id <=> ? AND status = 'PENDING'", userId, accountId) > 0;
    }

    public long addUnlock(Connection c, long userId, Long accountId, String type, String reason, Instant now) throws SQLException {
        return Sql.insert(c, "INSERT INTO account_unlock_requests (user_id, account_id, request_type, reason, created_at) VALUES (?,?,?,?,?)", userId, accountId, type, reason, now);
    }

    public List<UnlockRequest> unlocks(Connection c, String status, Long userId) throws SQLException {
        return Sql.list(c, SystemRepository::unlock, UNLOCK + "WHERE (? IS NULL OR x.status = ?) AND (? IS NULL OR x.user_id = ?) ORDER BY x.status = 'PENDING' DESC, x.id DESC LIMIT 500", status, status, userId, userId);
    }

    public Optional<UnlockRequest> lockUnlock(Connection c, long id) throws SQLException { return Sql.one(c, SystemRepository::unlock, UNLOCK + "WHERE x.id = ? FOR UPDATE OF x", id); }

    public void decideUnlock(Connection c, long id, boolean approved, long adminId, Instant now) throws SQLException {
        Sql.update(c, "UPDATE account_unlock_requests SET status = ?, decided_by = ?, decided_at = ? WHERE id = ? AND status = 'PENDING'", approved ? "APPROVED" : "REJECTED", adminId, now, id);
    }
}
