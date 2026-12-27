package com.bankguard.repository;

import com.bankguard.dto.Page;
import com.bankguard.dto.RuleResult;
import com.bankguard.dto.TransactionFilter;
import com.bankguard.exception.InvalidTransactionException;
import com.bankguard.fraud.engine.FraudAssessment;
import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.Transaction;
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
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** Transactions, their rule results and the simulated verification codes. */
public final class TransactionRepository {
    private static final String FROM = """
            FROM transactions t
            LEFT JOIN accounts sa ON sa.id = t.sender_account_id LEFT JOIN customers sc ON sc.id = sa.customer_id LEFT JOIN users su ON su.id = sc.user_id
            LEFT JOIN accounts ra ON ra.id = t.receiver_account_id LEFT JOIN customers rc ON rc.id = ra.customer_id LEFT JOIN users ru ON ru.id = rc.user_id
            """;
    private static final String SELECT = "SELECT t.*, sa.account_number AS sender_number, su.full_name AS sender_name, ra.account_number AS receiver_number, ru.full_name AS receiver_name " + FROM;

    private static Transaction map(ResultSet r) throws SQLException {
        String category = r.getString("risk_category");
        return new Transaction(r.getLong("id"), r.getString("reference"), TransactionType.valueOf(r.getString("transaction_type")), r.getBigDecimal("amount"),
                Sql.longOrNull(r, "sender_account_id"), r.getString("sender_number"), r.getString("sender_name"),
                Sql.longOrNull(r, "receiver_account_id"), r.getString("receiver_number"), r.getString("receiver_name"),
                r.getLong("initiated_by"), TransactionStatus.valueOf(r.getString("status")), Sql.intOrNull(r, "risk_score"), category == null ? null : RiskCategory.valueOf(category),
                r.getString("explanation"), r.getString("description"), r.getString("failure_reason"), r.getString("simulated_device"), r.getString("simulated_location"),
                Sql.instant(r, "created_at"), Sql.instant(r, "completed_at"));
    }

    public Optional<Transaction> find(Connection c, long id) throws SQLException { return Sql.one(c, TransactionRepository::map, SELECT + "WHERE t.id = ?", id); }
    public Optional<Transaction> findByReference(Connection c, String reference) throws SQLException { return Sql.one(c, TransactionRepository::map, SELECT + "WHERE t.reference = ?", reference); }
    public Optional<String> referenceOfKey(Connection c, String key) throws SQLException { return Sql.one(c, r -> r.getString(1), "SELECT reference FROM transactions WHERE idempotency_key = ?", key); }

    /** Locks the transaction row. The second of two approvals waits here and then sees the final state. */
    public Transaction lock(Connection c, long id) throws SQLException {
        Sql.one(c, r -> r.getLong(1), "SELECT id FROM transactions WHERE id = ? FOR UPDATE", id);
        return find(c, id).orElseThrow(() -> new InvalidTransactionException("This transaction does not exist."));
    }

    /** Values of a new row. */
    public record NewTransaction(String reference, String key, TransactionType type, BigDecimal amount, Long senderId, Long receiverId, long userId,
                                 TransactionStatus status, FraudAssessment risk, String description, String failure, String device, String location) { }

    public long insert(Connection c, NewTransaction n, Instant now) throws SQLException {
        FraudAssessment f = n.risk();
        long id = Sql.insert(c, """
                INSERT INTO transactions (reference, idempotency_key, transaction_type, amount, sender_account_id, receiver_account_id, initiated_by, status, risk_score, risk_category,
                  explanation, description, failure_reason, simulated_device, simulated_location, created_at, completed_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                n.reference(), n.key(), n.type(), n.amount(), n.senderId(), n.receiverId(), n.userId(), n.status(), f == null ? null : f.score(), f == null ? null : f.category(),
                f == null ? null : Text.cut(f.explanation(), 1500), n.description(), Text.cut(n.failure(), 250), n.device(), n.location(), now, n.status().isOpen() ? null : now, now);
        if (f != null) for (RuleResult r : f.results())
            Sql.update(c, "INSERT INTO fraud_rule_results (transaction_id, rule_id, triggered, contribution, explanation) VALUES (?,?,?,?,?)", id, r.ruleId(), r.triggered(), r.contribution(), Text.cut(r.explanation(), 400));
        return id;
    }

    /** Only allowed steps are possible: checked in Java and again by the WHERE clause. */
    public void changeStatus(Connection c, Transaction t, TransactionStatus to, String failure, Long decidedBy, Instant now) throws SQLException {
        if (!t.status().canBecome(to)) throw new InvalidTransactionException("The transaction " + t.reference() + " is already " + Text.label(t.status()).toLowerCase() + ".");
        int changed = Sql.update(c, "UPDATE transactions SET status = ?, failure_reason = ?, decided_by = ?, completed_at = ?, updated_at = ? WHERE id = ? AND status = ?", to, failure, decidedBy, now, now, t.id(), t.status());
        if (changed != 1) throw new InvalidTransactionException("The transaction was changed by somebody else. Load it again.");
    }

    public List<RuleResult> rules(Connection c, long id) throws SQLException {
        return Sql.list(c, r -> new RuleResult(r.getString("rule_id"), r.getString("name"), r.getBoolean("triggered"), r.getInt("contribution"), r.getString("explanation")),
                "SELECT x.*, f.name FROM fraud_rule_results x JOIN fraud_rules f ON f.id = x.rule_id WHERE x.transaction_id = ? ORDER BY x.contribution DESC, f.sort_order", id);
    }

    /** @param customerId only transactions of this customer, or null for all (staff) */
    public Page<Transaction> search(Connection c, Long customerId, Long accountId, TransactionFilter f, int page, int size) throws SQLException {
        StringBuilder w = new StringBuilder("WHERE 1 = 1 ");
        List<Object> v = new ArrayList<>();
        if (customerId != null) {
            // Others' held or failed payments to this customer stay private: incoming money is visible only once it has arrived.
            w.append("AND (sa.customer_id = ? OR (ra.customer_id = ? AND (t.status = 'APPROVED' OR t.sender_account_id IS NULL))) ");
            Collections.addAll(v, customerId, customerId);
        }
        if (accountId != null) { w.append("AND (t.sender_account_id = ? OR t.receiver_account_id = ?) "); Collections.addAll(v, accountId, accountId); }
        if (f.text() != null && !f.text().isBlank()) {
            w.append(customerId == null ? "AND CONCAT_WS(' ', t.reference, t.description, sa.account_number, ra.account_number, su.full_name, ru.full_name) LIKE ? ESCAPE '!' "
                    : "AND CONCAT_WS(' ', t.reference, t.description, su.full_name, ru.full_name) LIKE ? ESCAPE '!' ");
            v.add(Text.like(f.text()));
        }
        if (f.type() != null) { w.append("AND t.transaction_type = ? "); v.add(f.type()); }
        if (f.status() != null) { w.append("AND t.status = ? "); v.add(f.status()); }
        if (f.category() != null) { w.append("AND t.risk_category = ? "); v.add(f.category()); }
        if (f.from() != null) { w.append("AND t.created_at >= ? "); v.add(Dates.startOfDay(f.from())); }
        if (f.to() != null) { w.append("AND t.created_at < ? "); v.add(Dates.startOfDay(f.to().plusDays(1))); }
        if (f.minAmount() != null) { w.append("AND t.amount >= ? "); v.add(f.minAmount()); }
        if (f.maxAmount() != null) { w.append("AND t.amount <= ? "); v.add(f.maxAmount()); }
        long total = Sql.number(c, "SELECT COUNT(*) " + FROM + w, v.toArray());
        Collections.addAll(v, size, page * size);
        return new Page<>(Sql.list(c, TransactionRepository::map, SELECT + w + "ORDER BY " + f.sort().sql() + " LIMIT ? OFFSET ?", v.toArray()), total, page, size);
    }

    /** Approved money that left the account since a moment, for the daily limits. */
    public BigDecimal sentSince(Connection c, long accountId, TransactionType type, Instant from) throws SQLException {
        return Sql.one(c, r -> r.getBigDecimal(1), "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE sender_account_id = ? AND transaction_type = ? AND status = 'APPROVED' AND completed_at >= ?", accountId, type, from).orElse(BigDecimal.ZERO);
    }

    /** History for the fraud rules, oldest first. Money from other people counts as a deposit. */
    public List<FraudContext.Past> history(Connection c, long customerId, Instant from, int limit) throws SQLException {
        List<FraudContext.Past> rows = Sql.list(c, r -> new FraudContext.Past(
                        r.getBoolean("outgoing") ? TransactionType.valueOf(r.getString("transaction_type")) : TransactionType.DEPOSIT, r.getBigDecimal("amount"), Sql.instant(r, "created_at"),
                        r.getString("simulated_location"), r.getString("receiver"), TransactionStatus.valueOf(r.getString("status"))), """
                SELECT t.transaction_type, t.amount, t.created_at, t.simulated_location, t.status, ra.account_number AS receiver, COALESCE(sa.customer_id = ?, FALSE) AS outgoing
                FROM transactions t LEFT JOIN accounts sa ON sa.id = t.sender_account_id LEFT JOIN accounts ra ON ra.id = t.receiver_account_id
                WHERE (sa.customer_id = ? OR (ra.customer_id = ? AND t.status = 'APPROVED')) AND t.created_at >= ? AND t.status <> 'FAILED'
                ORDER BY t.created_at DESC, t.id DESC LIMIT ?""", customerId, customerId, customerId, from, limit);
        Collections.reverse(rows);
        return rows;
    }

    // ---- simulated verification codes

    public record Challenge(String hash, int attempts, Instant expiresAt) { @Override public String toString() { return "Challenge[hidden]"; } }

    public void saveChallenge(Connection c, long transactionId, String hash, Instant expires, Instant now) throws SQLException {
        Sql.update(c, "INSERT INTO verification_challenges (transaction_id, code_hash, expires_at, updated_at) VALUES (?,?,?,?) ON DUPLICATE KEY UPDATE code_hash = ?, expires_at = ?, updated_at = ?",
                transactionId, hash, expires, now, hash, expires, now);
    }

    public Optional<Challenge> challenge(Connection c, long transactionId) throws SQLException {
        return Sql.one(c, r -> new Challenge(r.getString("code_hash"), r.getInt("attempts"), Sql.instant(r, "expires_at")), "SELECT * FROM verification_challenges WHERE transaction_id = ?", transactionId);
    }

    public void countChallengeAttempt(Connection c, long transactionId, Instant now) throws SQLException {
        Sql.update(c, "UPDATE verification_challenges SET attempts = attempts + 1, updated_at = ? WHERE transaction_id = ?", now, transactionId);
    }

    public void removeChallenge(Connection c, long transactionId) throws SQLException { Sql.update(c, "DELETE FROM verification_challenges WHERE transaction_id = ?", transactionId); }
}
