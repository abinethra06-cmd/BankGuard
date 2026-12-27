package com.bankguard.repository;

import com.bankguard.dto.MonthValue;
import com.bankguard.dto.NamedValue;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;

/** Numbers for dashboards and reports. MySQL does the counting, so no large lists are loaded. */
public final class AnalyticsRepository {
    /** Stored times are UTC. India has a fixed offset of 5:30 hours without summer time. */
    private static final String MONTH = "DATE_FORMAT(%s + INTERVAL 330 MINUTE, '%%Y-%%m')";
    private static final String NOW_PAST = " t.created_at >= ? ";

    private static String month(String column) { return MONTH.formatted(column); }

    public long count(Connection c, String sql, Object... values) throws SQLException { return Sql.number(c, sql, values); }

    public BigDecimal sum(Connection c, String sql, Object... values) throws SQLException {
        return Sql.one(c, r -> r.getBigDecimal(1), sql, values).orElse(BigDecimal.ZERO);
    }

    private static List<NamedValue> named(Connection c, String sql, Object... values) throws SQLException {
        return Sql.list(c, r -> new NamedValue(r.getString(1), r.getBigDecimal(2)), sql, values);
    }

    private static List<MonthValue> months(Connection c, String sql, Object... values) throws SQLException {
        return Sql.list(c, r -> new MonthValue(YearMonth.parse(r.getString(1)), r.getBigDecimal(2), r.getBigDecimal(3)), sql, values);
    }

    // ---- one customer

    public List<MonthValue> incomeExpenses(Connection c, long customerId, Instant from) throws SQLException {
        return months(c, "SELECT " + month("l.created_at") + " AS m, SUM(IF(l.entry_type = 'CREDIT', l.amount, 0)), SUM(IF(l.entry_type = 'DEBIT', l.amount, 0)) "
                + "FROM ledger_entries l JOIN accounts a ON a.id = l.account_id WHERE a.customer_id = ? AND l.created_at >= ? GROUP BY m ORDER BY m", customerId, from);
    }

    public List<NamedValue> customerTrend(Connection c, long customerId, Instant from) throws SQLException {
        return named(c, "SELECT " + month("t.created_at") + " AS m, COUNT(*) FROM transactions t LEFT JOIN accounts s ON s.id = t.sender_account_id LEFT JOIN accounts r ON r.id = t.receiver_account_id "
                + "WHERE t.status = 'APPROVED' AND (s.customer_id = ? OR r.customer_id = ?) AND" + NOW_PAST + "GROUP BY m ORDER BY m", customerId, customerId, from);
    }

    /** Where the money went: cash withdrawals and the four largest receivers. */
    public List<NamedValue> spending(Connection c, long customerId, Instant from) throws SQLException {
        return named(c, """
                SELECT IF(t.transaction_type = 'WITHDRAWAL', 'Cash withdrawals', ru.full_name) AS name, SUM(t.amount) AS total
                FROM transactions t JOIN accounts s ON s.id = t.sender_account_id LEFT JOIN accounts r ON r.id = t.receiver_account_id
                LEFT JOIN customers rc ON rc.id = r.customer_id LEFT JOIN users ru ON ru.id = rc.user_id
                WHERE s.customer_id = ? AND t.status = 'APPROVED' AND t.created_at >= ? GROUP BY name ORDER BY total DESC LIMIT 5""", customerId, from);
    }

    public List<NamedValue> customerLocations(Connection c, long customerId) throws SQLException {
        return named(c, "SELECT COALESCE(t.simulated_location, 'Unknown'), COUNT(*) AS n FROM transactions t JOIN accounts s ON s.id = t.sender_account_id WHERE s.customer_id = ? GROUP BY 1 ORDER BY n DESC LIMIT 6", customerId);
    }

    public List<NamedValue> customerHours(Connection c, long customerId) throws SQLException {
        return named(c, "SELECT CONCAT(LPAD(FLOOR(HOUR(t.created_at + INTERVAL 330 MINUTE) / 4) * 4, 2, '0'), ' to ', LPAD(FLOOR(HOUR(t.created_at + INTERVAL 330 MINUTE) / 4) * 4 + 4, 2, '0'), ' h') AS part, COUNT(*) "
                + "FROM transactions t JOIN accounts s ON s.id = t.sender_account_id WHERE s.customer_id = ? GROUP BY part ORDER BY part", customerId);
    }

    // ---- bank

    public List<NamedValue> monthlyVolume(Connection c, Instant from) throws SQLException {
        return named(c, "SELECT " + month("t.created_at") + " AS m, SUM(t.amount) FROM transactions t WHERE t.status = 'APPROVED' AND" + NOW_PAST + "GROUP BY m ORDER BY m", from);
    }

    public List<NamedValue> accountStatus(Connection c) throws SQLException { return named(c, "SELECT status, COUNT(*) FROM accounts GROUP BY status ORDER BY FIELD(status, 'ACTIVE', 'PENDING', 'FROZEN', 'INACTIVE', 'REJECTED')"); }

    public List<NamedValue> registrations(Connection c, Instant from) throws SQLException {
        return named(c, "SELECT " + month("t.created_at") + " AS m, COUNT(*) FROM customers t WHERE" + NOW_PAST + "GROUP BY m ORDER BY m", from);
    }

    public List<MonthValue> depositsWithdrawals(Connection c, Instant from) throws SQLException {
        return months(c, "SELECT " + month("t.created_at") + " AS m, SUM(IF(t.transaction_type = 'DEPOSIT', t.amount, 0)), SUM(IF(t.transaction_type = 'WITHDRAWAL', t.amount, 0)) "
                + "FROM transactions t WHERE t.status = 'APPROVED' AND" + NOW_PAST + "GROUP BY m ORDER BY m", from);
    }

    // ---- fraud

    public List<NamedValue> riskDistribution(Connection c) throws SQLException {
        return named(c, "SELECT risk_category, COUNT(*) FROM transactions WHERE risk_category IS NOT NULL GROUP BY risk_category ORDER BY FIELD(risk_category, 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL')");
    }

    /** First number: all alerts of the month. Second number: later confirmed as fraud. */
    public List<MonthValue> fraudTrend(Connection c, Instant from) throws SQLException {
        return months(c, "SELECT " + month("f.created_at") + " AS m, COUNT(*), SUM(COALESCE(f.outcome, f.status) = 'CONFIRMED_FRAUD') FROM fraud_alerts f WHERE f.created_at >= ? GROUP BY m ORDER BY m", from);
    }

    public List<NamedValue> topRules(Connection c, int limit) throws SQLException {
        return named(c, "SELECT r.name, COUNT(*) AS n FROM fraud_rule_results x JOIN fraud_rules r ON r.id = x.rule_id WHERE x.triggered GROUP BY r.id, r.name ORDER BY n DESC, r.name LIMIT ?", limit);
    }

    public List<NamedValue> scoreBands(Connection c) throws SQLException {
        return named(c, "SELECT LEAST(FLOOR(risk_score / 10), 9) * 10 AS band, COUNT(*) FROM transactions WHERE risk_score IS NOT NULL GROUP BY band ORDER BY band");
    }

    public List<NamedValue> riskyCustomers(Connection c, int limit) throws SQLException {
        return named(c, """
                SELECT CONCAT(u.full_name, ' (', c.customer_code, ')'), COUNT(*) AS n FROM fraud_alerts f JOIN transactions t ON t.id = f.transaction_id JOIN accounts a ON a.id = t.sender_account_id
                JOIN customers c ON c.id = a.customer_id JOIN users u ON u.id = c.user_id WHERE f.risk_score >= 60 AND COALESCE(f.outcome, f.status) <> 'FALSE_POSITIVE' GROUP BY c.id, u.full_name, c.customer_code ORDER BY n DESC, u.full_name LIMIT ?""", limit);
    }
}
