package com.bankguard.repository;

import com.bankguard.dto.AlertFilter;
import com.bankguard.dto.RulePerformance;
import com.bankguard.exception.InvalidTransactionException;
import com.bankguard.model.AlertStatus;
import com.bankguard.model.FraudAlert;
import com.bankguard.model.InvestigationRecord;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.SimulationRecord;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.util.Dates;
import com.bankguard.util.Text;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Rule settings, alerts, investigation steps and laboratory runs. */
public final class FraudRepository {
    private static final String ALERT = """
            SELECT f.*, t.reference, t.transaction_type, t.amount, t.status AS transaction_status, c.id AS customer_id, c.customer_code, u.full_name AS customer_name, an.full_name AS analyst_name
            FROM fraud_alerts f JOIN transactions t ON t.id = f.transaction_id
            JOIN accounts a ON a.id = COALESCE(t.sender_account_id, t.receiver_account_id) JOIN customers c ON c.id = a.customer_id JOIN users u ON u.id = c.user_id
            LEFT JOIN users an ON an.id = f.assigned_to
            """;

    // ---- rules

    public List<RuleConfig> rules(Connection c) throws SQLException {
        return Sql.list(c, r -> new RuleConfig(r.getString("id"), r.getString("name"), r.getString("description"), r.getString("threshold_label"), r.getInt("weight"),
                r.getBigDecimal("threshold"), r.getInt("window_minutes"), r.getBoolean("enabled")), "SELECT * FROM fraud_rules ORDER BY sort_order");
    }

    public int updateRule(Connection c, String id, int weight, BigDecimal threshold, int window, boolean enabled, Instant now) throws SQLException {
        return Sql.update(c, "UPDATE fraud_rules SET weight = ?, threshold = ?, window_minutes = ?, enabled = ?, updated_at = ? WHERE id = ?", weight, threshold, window, enabled, now, id);
    }

    public List<RulePerformance> performance(Connection c, Instant from, Instant to) throws SQLException {
        return Sql.list(c, r -> new RulePerformance(r.getString("id"), r.getString("name"), r.getLong("evaluated"), r.getLong("fired"), r.getLong("confirmed"), r.getLong("false_positives")), """
                SELECT r.id, r.name, COUNT(t.id) AS evaluated, COALESCE(SUM(t.id IS NOT NULL AND x.triggered), 0) AS fired,
                       COALESCE(SUM(x.triggered AND COALESCE(f.outcome, f.status) = 'CONFIRMED_FRAUD' AND t.id IS NOT NULL), 0) AS confirmed,
                       COALESCE(SUM(x.triggered AND COALESCE(f.outcome, f.status) = 'FALSE_POSITIVE' AND t.id IS NOT NULL), 0) AS false_positives
                FROM fraud_rules r LEFT JOIN fraud_rule_results x ON x.rule_id = r.id
                LEFT JOIN transactions t ON t.id = x.transaction_id AND t.created_at >= ? AND t.created_at < ? LEFT JOIN fraud_alerts f ON f.transaction_id = t.id
                GROUP BY r.id, r.name ORDER BY fired DESC, r.name""", from, to);
    }

    // ---- alerts

    private static FraudAlert alert(ResultSet r) throws SQLException {
        String outcome = r.getString("outcome");
        return new FraudAlert(r.getLong("id"), r.getLong("transaction_id"), r.getString("reference"), r.getString("source"), TransactionType.valueOf(r.getString("transaction_type")), r.getBigDecimal("amount"),
                r.getLong("customer_id"), r.getString("customer_name"), r.getString("customer_code"), r.getInt("risk_score"), RiskCategory.valueOf(r.getString("risk_category")),
                AlertStatus.valueOf(r.getString("status")), outcome == null ? null : AlertStatus.valueOf(outcome), Sql.longOrNull(r, "assigned_to"), r.getString("analyst_name"),
                TransactionStatus.valueOf(r.getString("transaction_status")), Sql.instant(r, "created_at"), Sql.instant(r, "resolved_at"));
    }

    public long addAlert(Connection c, long transactionId, String source, int score, RiskCategory category, Instant now) throws SQLException {
        return Sql.insert(c, "INSERT INTO fraud_alerts (transaction_id, source, risk_score, risk_category, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?)", transactionId, source, score, category, AlertStatus.OPEN, now, now);
    }

    public Optional<FraudAlert> alert(Connection c, long id) throws SQLException { return Sql.one(c, FraudRepository::alert, ALERT + "WHERE f.id = ?", id); }
    public Optional<FraudAlert> alertOf(Connection c, long transactionId) throws SQLException { return Sql.one(c, FraudRepository::alert, ALERT + "WHERE f.transaction_id = ?", transactionId); }

    public FraudAlert lockAlert(Connection c, long id) throws SQLException {
        Sql.one(c, r -> r.getLong(1), "SELECT id FROM fraud_alerts WHERE id = ? FOR UPDATE", id);
        return alert(c, id).orElseThrow(() -> new InvalidTransactionException("This alert does not exist."));
    }

    /** @param customerId only alerts of this customer, or null for all */
    public List<FraudAlert> alerts(Connection c, Long customerId, AlertFilter f, boolean onlyActive, int limit) throws SQLException {
        StringBuilder w = new StringBuilder("WHERE 1 = 1 ");
        List<Object> v = new ArrayList<>();
        if (customerId != null) { w.append("AND c.id = ? "); v.add(customerId); }
        if (onlyActive) w.append("AND f.status IN ('OPEN','ASSIGNED','UNDER_INVESTIGATION') ");
        if (f.customer() != null && !f.customer().isBlank()) { w.append("AND CONCAT_WS(' ', u.full_name, c.customer_code, t.reference) LIKE ? ESCAPE '!' "); v.add(Text.like(f.customer())); }
        if (f.category() != null) { w.append("AND f.risk_category = ? "); v.add(f.category()); }
        if (f.status() != null) { w.append("AND f.status = ? "); v.add(f.status()); }
        if (f.from() != null) { w.append("AND f.created_at >= ? "); v.add(Dates.startOfDay(f.from())); }
        if (f.to() != null) { w.append("AND f.created_at < ? "); v.add(Dates.startOfDay(f.to().plusDays(1))); }
        v.add(limit);
        return Sql.list(c, FraudRepository::alert, ALERT + w + "ORDER BY f.created_at DESC, f.id DESC LIMIT ?", v.toArray());
    }

    public void updateAlert(Connection c, FraudAlert a, AlertStatus to, AlertStatus outcome, Long analyst, Instant now) throws SQLException {
        if (!a.status().canBecome(to)) throw new InvalidTransactionException("An alert that is " + Text.label(a.status()).toLowerCase() + " cannot become " + Text.label(to).toLowerCase() + ".");
        Sql.update(c, "UPDATE fraud_alerts SET status = ?, outcome = ?, assigned_to = ?, resolved_at = ?, updated_at = ? WHERE id = ?", to, outcome, analyst, to == AlertStatus.RESOLVED ? now : null, now, a.id());
    }

    /** How often an account received money in suspicious transactions. False positives do not count. */
    public int receiverAlerts(Connection c, long accountId, Instant from) throws SQLException {
        return (int) Sql.number(c, "SELECT COUNT(*) FROM fraud_alerts f JOIN transactions t ON t.id = f.transaction_id WHERE t.receiver_account_id = ? AND f.created_at >= ? AND COALESCE(f.outcome, f.status) <> 'FALSE_POSITIVE'", accountId, from);
    }

    public void addStep(Connection c, long alertId, long analystId, String action, String note, Instant now) throws SQLException {
        Sql.update(c, "INSERT INTO investigation_records (alert_id, analyst_id, action, note, created_at) VALUES (?,?,?,?,?)", alertId, analystId, action, note, now);
    }

    public List<InvestigationRecord> steps(Connection c, long alertId) throws SQLException {
        return Sql.list(c, r -> new InvestigationRecord(r.getLong("id"), r.getString("full_name"), r.getString("action"), r.getString("note"), Sql.instant(r, "created_at")),
                "SELECT i.*, u.full_name FROM investigation_records i JOIN users u ON u.id = i.analyst_id WHERE i.alert_id = ? ORDER BY i.id", alertId);
    }

    // ---- laboratory

    public void addSimulation(Connection c, long userId, SimulationRecord s) throws SQLException {
        Sql.update(c, "INSERT INTO simulation_records (user_id, scenario, amount, input_summary, risk_score, risk_category, decision, triggered_rules, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                userId, s.scenario(), s.amount(), Text.cut(s.input(), 600), s.score(), s.category(), s.decision(), Text.cut(s.rules(), 500), s.createdAt());
    }

    public List<SimulationRecord> simulations(Connection c, long userId, int limit) throws SQLException {
        return Sql.list(c, r -> new SimulationRecord(r.getLong("id"), r.getString("scenario"), r.getBigDecimal("amount"), r.getString("input_summary"), r.getInt("risk_score"),
                RiskCategory.valueOf(r.getString("risk_category")), r.getString("decision"), r.getString("triggered_rules"), Sql.instant(r, "created_at")), "SELECT * FROM simulation_records WHERE user_id = ? ORDER BY id DESC LIMIT ?", userId, limit);
    }

    public int clearSimulations(Connection c, long userId) throws SQLException { return Sql.update(c, "DELETE FROM simulation_records WHERE user_id = ?", userId); }
}
