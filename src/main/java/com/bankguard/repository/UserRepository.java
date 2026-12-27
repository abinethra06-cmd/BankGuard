package com.bankguard.repository;

import com.bankguard.dto.Page;
import com.bankguard.dto.RegistrationRequest;
import com.bankguard.model.Customer;
import com.bankguard.model.Role;
import com.bankguard.model.User;
import com.bankguard.util.Text;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Logins, login attempts and customer profiles. */
public final class UserRepository {
    private static final String USER = "SELECT u.*, r.name AS role_name FROM users u JOIN roles r ON r.id = u.role_id ";
    private static final String CUSTOMER = """
            SELECT c.*, u.full_name, u.email, u.active, u.locked_until,
                   (SELECT COUNT(*) FROM accounts a WHERE a.customer_id = c.id) AS account_count
            FROM customers c JOIN users u ON u.id = c.user_id
            """;

    private static User user(ResultSet r) throws SQLException {
        return new User(r.getLong("id"), Role.valueOf(r.getString("role_name")), r.getString("full_name"), r.getString("email"), r.getString("password_hash"),
                r.getBoolean("active"), r.getInt("failed_attempts"), Sql.instant(r, "locked_until"), Sql.instant(r, "last_login_at"), Sql.instant(r, "created_at"));
    }

    private static Customer customer(ResultSet r) throws SQLException {
        return new Customer(r.getLong("id"), r.getLong("user_id"), r.getString("customer_code"), r.getString("full_name"), r.getString("email"), r.getString("phone"),
                r.getDate("date_of_birth").toLocalDate(), r.getString("address"), r.getString("city"), r.getBoolean("active"), Sql.instant(r, "locked_until"),
                Sql.instant(r, "created_at"), r.getInt("account_count"));
    }

    public Optional<User> findByEmail(Connection c, String email) throws SQLException { return Sql.one(c, UserRepository::user, USER + "WHERE u.email = ?", email); }
    public Optional<User> findById(Connection c, long id) throws SQLException { return Sql.one(c, UserRepository::user, USER + "WHERE u.id = ?", id); }

    /** Locks the row, so that two failed logins at the same moment are both counted. */
    public User lock(Connection c, long id) throws SQLException {
        // Locks only the table users. The application user may not lock the read-only table roles.
        Sql.one(c, r -> r.getLong(1), "SELECT id FROM users WHERE id = ? FOR UPDATE", id);
        return findById(c, id).orElseThrow();
    }

    public List<Long> idsWithRole(Connection c, Role role) throws SQLException {
        return Sql.list(c, r -> r.getLong(1), "SELECT id FROM users WHERE role_id = ? AND active", role.id());
    }

    public long insertUser(Connection c, Role role, String name, String email, String hash, Instant now) throws SQLException {
        return Sql.insert(c, "INSERT INTO users (role_id, full_name, email, password_hash, created_at, updated_at) VALUES (?,?,?,?,?,?)", role.id(), name, email, hash, now, now);
    }

    public long insertCustomer(Connection c, long userId, RegistrationRequest q, String phone, String pinHash, Instant now) throws SQLException {
        long id = Sql.insert(c, "INSERT INTO customers (user_id, customer_code, phone, date_of_birth, address, city, pin_hash, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)",
                userId, "TMP" + userId, phone, q.dateOfBirth(), q.address().strip(), q.city().strip(), pinHash, now, now);
        // The code contains the primary key, so it is unique without another check.
        Sql.update(c, "UPDATE customers SET customer_code = ? WHERE id = ?", "CUST" + (100000 + id), id);
        return id;
    }

    public void setAttempts(Connection c, long userId, int attempts, Instant lockedUntil, Instant now) throws SQLException {
        Sql.update(c, "UPDATE users SET failed_attempts = ?, locked_until = ?, updated_at = ? WHERE id = ?", attempts, lockedUntil, now, userId);
    }

    public void loggedIn(Connection c, long userId, Instant now) throws SQLException {
        Sql.update(c, "UPDATE users SET failed_attempts = 0, locked_until = NULL, last_login_at = ?, updated_at = ? WHERE id = ?", now, now, userId);
    }

    public void setPassword(Connection c, long userId, String hash, Instant now) throws SQLException {
        Sql.update(c, "UPDATE users SET password_hash = ?, updated_at = ? WHERE id = ?", hash, now, userId);
    }

    public void setActive(Connection c, long userId, boolean active, Instant now) throws SQLException {
        Sql.update(c, "UPDATE users SET active = ?, updated_at = ? WHERE id = ?", active, now, userId);
    }

    public void addLoginAttempt(Connection c, long userId, boolean successful, String device, Instant now) throws SQLException {
        Sql.update(c, "INSERT INTO login_attempts (user_id, successful, simulated_device, attempted_at) VALUES (?,?,?,?)", userId, successful, device, now);
    }

    public List<Instant> failedLogins(Connection c, long userId, Instant from) throws SQLException {
        return Sql.list(c, r -> Sql.instant(r, "attempted_at"), "SELECT attempted_at FROM login_attempts WHERE user_id = ? AND successful = FALSE AND attempted_at >= ? ORDER BY attempted_at", userId, from);
    }

    // ---- customers

    public Optional<Customer> customerByUser(Connection c, long userId) throws SQLException { return Sql.one(c, UserRepository::customer, CUSTOMER + "WHERE c.user_id = ?", userId); }
    public Optional<Customer> customer(Connection c, long id) throws SQLException { return Sql.one(c, UserRepository::customer, CUSTOMER + "WHERE c.id = ?", id); }

    /** @param state ACTIVE, INACTIVE, LOCKED or null */
    public Page<Customer> search(Connection c, String text, String state, Instant now, int page, int size) throws SQLException {
        String like = Text.like(text == null ? "" : text);
        String where = "WHERE CONCAT_WS(' ', u.full_name, u.email, c.phone, c.customer_code, c.city) LIKE ? ESCAPE '!' "
                + "AND (? IS NULL OR (? = 'ACTIVE' AND u.active) OR (? = 'INACTIVE' AND NOT u.active) OR (? = 'LOCKED' AND u.locked_until > ?)) ";
        Object[] v = {like, state, state, state, state, now};
        long total = Sql.number(c, "SELECT COUNT(*) FROM customers c JOIN users u ON u.id = c.user_id " + where, v);
        Object[] paged = {like, state, state, state, state, now, size, page * size};
        return new Page<>(Sql.list(c, UserRepository::customer, CUSTOMER + where + "ORDER BY u.full_name, c.id LIMIT ? OFFSET ?", paged), total, page, size);
    }

    public void updateProfile(Connection c, long customerId, String phone, String address, String city, Instant now) throws SQLException {
        Sql.update(c, "UPDATE customers SET phone = ?, address = ?, city = ?, updated_at = ? WHERE id = ?", phone, address, city, now, customerId);
    }

    /** Transaction PIN data. The hash never leaves the service layer. */
    public record Pin(String hash, int failedAttempts, Instant lockedUntil) { @Override public String toString() { return "Pin[hidden]"; } }

    public Pin pin(Connection c, long customerId, boolean lock) throws SQLException {
        return Sql.one(c, r -> new Pin(r.getString("pin_hash"), r.getInt("pin_failed_attempts"), Sql.instant(r, "pin_locked_until")),
                "SELECT pin_hash, pin_failed_attempts, pin_locked_until FROM customers WHERE id = ?" + (lock ? " FOR UPDATE" : ""), customerId).orElseThrow();
    }

    public void setPinAttempts(Connection c, long customerId, int attempts, Instant lockedUntil, Instant now) throws SQLException {
        Sql.update(c, "UPDATE customers SET pin_failed_attempts = ?, pin_locked_until = ?, updated_at = ? WHERE id = ?", attempts, lockedUntil, now, customerId);
    }

    public void setPin(Connection c, long customerId, String hash, Instant now) throws SQLException {
        Sql.update(c, "UPDATE customers SET pin_hash = ?, pin_failed_attempts = 0, pin_locked_until = NULL, updated_at = ? WHERE id = ?", hash, now, customerId);
    }

    // ---- simulated devices

    /** Remembers the device and returns when it was first seen before now, or null if it is new. */
    public Instant seeDevice(Connection c, long customerId, String device, Instant now) throws SQLException {
        Optional<Instant> first = Sql.one(c, r -> Sql.instant(r, "first_seen_at"), "SELECT first_seen_at FROM devices WHERE customer_id = ? AND device_name = ?", customerId, device);
        Sql.update(c, "INSERT INTO devices (customer_id, device_name, first_seen_at, last_seen_at) VALUES (?,?,?,?) ON DUPLICATE KEY UPDATE last_seen_at = ?", customerId, device, now, now, now);
        return first.orElse(null);
    }
}
