package com.bankguard.repository;

import com.bankguard.dto.Page;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.AccountType;
import com.bankguard.model.Beneficiary;
import com.bankguard.model.LedgerEntry;
import com.bankguard.model.TransactionType;
import com.bankguard.util.Text;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Bank accounts, saved receivers and the ledger. */
public final class AccountRepository {
    private static final String ACCOUNT = "SELECT a.*, u.full_name, u.id AS owner_user_id FROM accounts a JOIN customers c ON c.id = a.customer_id JOIN users u ON u.id = c.user_id ";
    private static final String BENEFICIARY = """
            SELECT b.*, a.account_number, u.full_name FROM beneficiaries b
            JOIN accounts a ON a.id = b.account_id JOIN customers c ON c.id = a.customer_id JOIN users u ON u.id = c.user_id
            """;

    private static Account account(ResultSet r) throws SQLException {
        return new Account(r.getLong("id"), r.getLong("customer_id"), r.getLong("owner_user_id"), r.getString("full_name"), r.getString("account_number"),
                AccountType.valueOf(r.getString("account_type")), AccountStatus.valueOf(r.getString("status")), r.getBigDecimal("balance"), r.getBigDecimal("minimum_balance"),
                r.getString("status_reason"), Sql.instant(r, "created_at"));
    }

    public Optional<Account> find(Connection c, long id) throws SQLException { return Sql.one(c, AccountRepository::account, ACCOUNT + "WHERE a.id = ?", id); }
    public Optional<Account> findByNumber(Connection c, String number) throws SQLException { return Sql.one(c, AccountRepository::account, ACCOUNT + "WHERE a.account_number = ?", number); }

    /** SELECT ... FOR UPDATE: other transactions wait here until we commit or roll back. */
    public Account lock(Connection c, long id) throws SQLException {
        Sql.one(c, r -> r.getLong(1), "SELECT id FROM accounts WHERE id = ? FOR UPDATE", id);
        return find(c, id).orElseThrow();
    }

    public List<Account> ofCustomer(Connection c, long customerId) throws SQLException {
        return Sql.list(c, AccountRepository::account, ACCOUNT + "WHERE a.customer_id = ? ORDER BY a.id", customerId);
    }

    public Page<Account> search(Connection c, String text, AccountStatus status, AccountType type, int page, int size) throws SQLException {
        String where = "WHERE CONCAT_WS(' ', u.full_name, a.account_number, c.customer_code) LIKE ? ESCAPE '!' AND (? IS NULL OR a.status = ?) AND (? IS NULL OR a.account_type = ?) ";
        String like = Text.like(text == null ? "" : text);
        long total = Sql.number(c, "SELECT COUNT(*) FROM accounts a JOIN customers c ON c.id = a.customer_id JOIN users u ON u.id = c.user_id " + where, like, status, status, type, type);
        return new Page<>(Sql.list(c, AccountRepository::account, ACCOUNT + where + "ORDER BY a.created_at DESC, a.id DESC LIMIT ? OFFSET ?", like, status, status, type, type, size, page * size), total, page, size);
    }

    public boolean numberExists(Connection c, String number) throws SQLException { return Sql.number(c, "SELECT COUNT(*) FROM accounts WHERE account_number = ?", number) > 0; }

    public long insert(Connection c, long customerId, String number, AccountType type, BigDecimal minimum, Instant now) throws SQLException {
        return Sql.insert(c, "INSERT INTO accounts (customer_id, account_number, account_type, status, minimum_balance, created_at, updated_at) VALUES (?,?,?,?,?,?,?)",
                customerId, number, type, AccountStatus.PENDING, minimum, now, now);
    }

    public void setStatus(Connection c, long id, AccountStatus status, String reason, Instant now) throws SQLException {
        Sql.update(c, "UPDATE accounts SET status = ?, status_reason = ?, approved_at = IF(? = 'ACTIVE' AND approved_at IS NULL, ?, approved_at), updated_at = ? WHERE id = ?", status, reason, status, now, now, id);
    }

    public void setMinimum(Connection c, long id, BigDecimal minimum, Instant now) throws SQLException {
        Sql.update(c, "UPDATE accounts SET minimum_balance = ?, updated_at = ? WHERE id = ?", minimum, now, id);
    }

    // ---- ledger

    /** Changes the balance and writes the matching ledger line. The caller holds the row lock of the account. */
    public BigDecimal post(Connection c, Account account, long transactionId, String entryType, BigDecimal amount, Instant now) throws SQLException {
        BigDecimal after = entryType.equals("DEBIT") ? account.balance().subtract(amount) : account.balance().add(amount);
        Sql.update(c, "UPDATE accounts SET balance = ?, updated_at = ? WHERE id = ?", after, now, account.id());
        Sql.update(c, "INSERT INTO ledger_entries (transaction_id, account_id, entry_type, amount, balance_after, created_at) VALUES (?,?,?,?,?,?)", transactionId, account.id(), entryType, amount, after, now);
        return after;
    }

    public List<LedgerEntry> ledger(Connection c, long accountId, Instant from, Instant to, int limit) throws SQLException {
        return Sql.list(c, r -> new LedgerEntry(r.getLong("id"), accountId, r.getString("entry_type"), r.getBigDecimal("amount"), r.getBigDecimal("balance_after"), Sql.instant(r, "created_at"),
                        r.getString("reference"), TransactionType.valueOf(r.getString("transaction_type")), r.getString("description"), r.getString("other")),
                """
                SELECT l.*, t.reference, t.transaction_type, t.description, u.full_name AS other
                FROM ledger_entries l JOIN transactions t ON t.id = l.transaction_id
                LEFT JOIN accounts a ON a.id = IF(l.entry_type = 'DEBIT', t.receiver_account_id, t.sender_account_id)
                LEFT JOIN customers c ON c.id = a.customer_id LEFT JOIN users u ON u.id = c.user_id
                WHERE l.account_id = ? AND l.created_at >= ? AND l.created_at < ? ORDER BY l.id LIMIT ?""", accountId, from, to, limit);
    }

    /** Balance at a moment, taken from the ledger and not from the current balance. */
    public BigDecimal balanceBefore(Connection c, long accountId, Instant time) throws SQLException {
        return Sql.one(c, r -> r.getBigDecimal(1), "SELECT balance_after FROM ledger_entries WHERE account_id = ? AND created_at < ? ORDER BY id DESC LIMIT 1", accountId, time).orElse(BigDecimal.ZERO);
    }

    /** Accounts whose balance differs from the sum of their ledger. Must always be 0. */
    public long unbalancedAccounts(Connection c) throws SQLException {
        return Sql.number(c, """
                SELECT COUNT(*) FROM (SELECT a.id FROM accounts a LEFT JOIN ledger_entries l ON l.account_id = a.id
                GROUP BY a.id, a.balance HAVING a.balance <> COALESCE(SUM(IF(l.entry_type = 'CREDIT', l.amount, -l.amount)), 0)) x""");
    }

    // ---- beneficiaries

    private static Beneficiary beneficiary(ResultSet r) throws SQLException {
        return new Beneficiary(r.getLong("id"), r.getLong("customer_id"), r.getLong("account_id"), r.getString("account_number"), r.getString("full_name"), r.getString("nickname"),
                r.getBoolean("active"), Sql.instant(r, "created_at"), Sql.instant(r, "removed_at"));
    }

    public List<Beneficiary> beneficiaries(Connection c, long customerId, boolean withRemoved) throws SQLException {
        return Sql.list(c, AccountRepository::beneficiary, BENEFICIARY + "WHERE b.customer_id = ? AND (b.active OR ?) ORDER BY b.active DESC, b.created_at DESC", customerId, withRemoved);
    }

    public Optional<Beneficiary> activeBeneficiary(Connection c, long customerId, long accountId) throws SQLException {
        return Sql.one(c, AccountRepository::beneficiary, BENEFICIARY + "WHERE b.customer_id = ? AND b.account_id = ? AND b.active", customerId, accountId);
    }

    public Optional<Beneficiary> beneficiary(Connection c, long id) throws SQLException { return Sql.one(c, AccountRepository::beneficiary, BENEFICIARY + "WHERE b.id = ?", id); }

    public long addBeneficiary(Connection c, long customerId, long accountId, String nickname, Instant now) throws SQLException {
        return Sql.insert(c, "INSERT INTO beneficiaries (customer_id, account_id, nickname, created_at) VALUES (?,?,?,?)", customerId, accountId, nickname, now);
    }

    public int removeBeneficiary(Connection c, long id, Instant now) throws SQLException {
        return Sql.update(c, "UPDATE beneficiaries SET active = FALSE, removed_at = ? WHERE id = ? AND active", now, id);
    }
}
