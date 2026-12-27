package com.bankguard.service;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.TestClock;
import com.bankguard.config.AppConfig;
import com.bankguard.config.AppContext;
import com.bankguard.config.Database;
import com.bankguard.dto.RegistrationRequest;
import com.bankguard.dto.TransactionDetails;
import com.bankguard.dto.TransactionRequest;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.AccountType;
import com.bankguard.model.Role;
import com.bankguard.model.TransactionType;
import com.bankguard.repository.AccountRepository;
import com.bankguard.repository.Sql;
import com.bankguard.repository.UserRepository;
import com.bankguard.security.PasswordHasher;
import com.bankguard.security.Session;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;

/**
 * Base of the tests with a real MySQL server. They run only against the separate test database (DB_TEST_NAME)
 * and delete its content before each test. Three checks make sure that this is never the main database.
 */
abstract class MySqlTestBase {
    static final char[] PASSWORD = "Strong@123".toCharArray();
    static final char[] PIN = "2580".toCharArray();
    private static final String[] TABLES = {"simulation_records", "verification_challenges", "account_unlock_requests", "customer_complaints", "notifications", "audit_logs", "login_attempts",
            "investigation_records", "fraud_alerts", "fraud_rule_results", "ledger_entries", "transactions", "beneficiaries", "devices", "accounts", "customers", "users"};
    static Database db;
    final TestClock clock = TestClock.at("2026-06-15T14:00");
    final PasswordHasher hasher = new PasswordHasher(1000);
    AppContext app;
    Session admin;
    Session analyst;
    private int people;

    @BeforeAll static void connect() {
        AppConfig config = AppConfig.load();
        String name = config.get("DB_TEST_NAME").orElse("bankguard_test");
        if (!name.contains("test") || name.equals(config.get("DB_NAME").orElse(""))) throw new IllegalStateException("DB_TEST_NAME must contain \"test\" and must differ from DB_NAME.");
        Map<String, String> v = new HashMap<>(Map.of("DB_TEST_NAME", name, "DB_HOST", config.get("DB_HOST").orElse("localhost"), "DB_PORT", config.get("DB_PORT").orElse("3306")));
        config.get("DB_OPTIONS").ifPresent(o -> v.put("DB_OPTIONS", o));
        db = new Database(new AppConfig(v).jdbcUrl("DB_TEST_NAME"), config.require("DB_USER"), config.require("DB_PASSWORD"));
        String connected = db.read(c -> Sql.one(c, r -> r.getString(1), "SELECT DATABASE()").orElse(""));
        if (!connected.contains("test")) throw new IllegalStateException("Connected to " + connected + " instead of a test database.");
    }

    @AfterAll static void disconnect() { db.close(); }

    @BeforeEach void prepare() {
        db.inTransaction(c -> {
            for (String t : TABLES) Sql.update(c, "DELETE FROM " + t);
            Sql.update(c, "UPDATE fraud_rules SET enabled = TRUE");
            return null;
        });
        app = new AppContext(db, clock, hasher);
        admin = staff(Role.ADMIN, "admin@example.com");
        analyst = staff(Role.ANALYST, "analyst@example.com");
    }

    private Session staff(Role role, String email) {
        db.inTransaction(c -> new UserRepository().insertUser(c, role, "Staff " + role.label(), email, hasher.hash(PASSWORD), clock.instant()));
        return app.auth().login(email, PASSWORD, "Office desktop");
    }

    Session customer() {
        int n = ++people;
        String email = "customer" + n + "@example.com";
        app.auth().register(new RegistrationRequest("Customer " + (char) ('A' + n), email, "98765" + (10000 + n), LocalDate.of(1995, 5, 5), "1 Test Street", "Chennai", AccountType.SAVINGS, PASSWORD, PASSWORD, PIN));
        return app.auth().login(email, PASSWORD, "Personal laptop");
    }

    /** A customer with an approved account and money, whose device is known for two days. */
    Session funded(String balance) {
        Session s = customer();
        app.accounts().changeStatus(admin, account(s).id(), AccountStatus.ACTIVE, null);
        app.transactions().submit(s, request(TransactionType.DEPOSIT, s, null, balance));
        clock.advance(Duration.ofDays(2));
        admin = app.auth().login("admin@example.com", PASSWORD, "Office desktop");
        analyst = app.auth().login("analyst@example.com", PASSWORD, "Office desktop");
        return app.auth().login(s.email(), PASSWORD, "Personal laptop");
    }

    Session again(Session s) { return app.auth().login(s.email(), PASSWORD, "Personal laptop"); }

    Account account(Session s) { return db.read(c -> new AccountRepository().ofCustomer(c, s.customerId())).getFirst(); }

    BigDecimal balance(Session s) { return account(s).balance(); }

    TransactionRequest request(TransactionType type, Session s, Session to, String amount) { return request(type, s, to, amount, UUID.randomUUID().toString()); }

    TransactionRequest request(TransactionType type, Session s, Session to, String amount, String key) {
        return new TransactionRequest(type, account(s).id(), to == null ? null : account(to).number(), new BigDecimal(amount), PIN, "Test", "Personal laptop", "Chennai", key);
    }

    TransactionDetails transfer(Session from, Session to, String amount) { return app.transactions().submit(from, request(TransactionType.TRANSFER, from, to, amount)); }

    long count(String table) { return db.read(c -> Sql.number(c, "SELECT COUNT(*) FROM " + table)); }

    /** True if each balance equals the sum of its ledger lines. */
    boolean ledgerIsConsistent() { return db.read(c -> new AccountRepository().unbalancedAccounts(c)) == 0; }

    static void money(String expected, BigDecimal actual) { assertEquals(new BigDecimal(expected), actual); }
}
