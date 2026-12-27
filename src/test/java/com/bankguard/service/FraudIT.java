package com.bankguard.service;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.dto.AlertFilter;
import com.bankguard.dto.CustomerDashboard;
import com.bankguard.dto.RulePerformance;
import com.bankguard.dto.TransactionRequest;
import com.bankguard.exception.AuthenticationException;
import com.bankguard.exception.AuthorizationException;
import com.bankguard.exception.InvalidTransactionException;
import com.bankguard.exception.TransactionLimitExceededException;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.AlertStatus;
import com.bankguard.model.Role;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.report.ReportType;
import com.bankguard.repository.Sql;
import com.bankguard.security.Session;
import com.bankguard.simulation.Scenario;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** Fraud engine, verification, manual review, reports and the laboratory on a real MySQL server. */
class FraudIT extends MySqlTestBase {
    /** Large (30), new device (20) and high amount to an unknown receiver (20) make 70 points: manual review. */
    private long underReview(Session a, Session b) {
        for (int i = 0; i < 5; i++) {
            transfer(a, b, "500");
            clock.advance(Duration.ofHours(30));
            a = again(a);
        }
        TransactionRequest q = new TransactionRequest(TransactionType.TRANSFER, account(a).id(), account(b).number(), new BigDecimal("30000"), PIN, "Test", "New phone", "Chennai", UUID.randomUUID().toString());
        Transaction t = app.transactions().submit(a, q).transaction();
        assertEquals(TransactionStatus.PENDING_REVIEW, t.status(), t.explanation());
        assertEquals(70, t.riskScore());
        analyst = app.auth().login("analyst@example.com", PASSWORD, "Office desktop");
        admin = app.auth().login("admin@example.com", PASSWORD, "Office desktop");
        return t.id();
    }

    private long startCase(long transaction) {
        long alert = app.investigations().queue(analyst, AlertFilter.none()).stream().filter(x -> x.transactionId() == transaction).findFirst().orElseThrow().id();
        app.investigations().take(analyst, alert);
        app.investigations().start(analyst, alert);
        return alert;
    }

    @Test void waitingTransactionsDoNotMoveMoney() {
        Session a = funded("90000");
        Session b = funded("100");
        Session s = again(a);
        long id = underReview(s, b);
        money("87500.00", balance(a));
        assertEquals(12, app.transactions().details(analyst, id).rules().size());
        assertTrue(ledgerIsConsistent());
    }

    @Test void approvalMovesMoneyExactlyOnce() {
        Session a = funded("90000");
        Session b = funded("100");
        long id = underReview(again(a), b);
        long alert = startCase(id);
        app.transactions().decide(analyst, id, true, "Customer confirmed by phone");
        money("57500.00", balance(a));
        assertThrows(InvalidTransactionException.class, () -> app.transactions().decide(analyst, id, true, "Second click"));
        assertThrows(InvalidTransactionException.class, () -> app.transactions().decide(analyst, id, false, "Changed my mind"));
        money("57500.00", balance(a));
        app.investigations().conclude(analyst, alert, false, "Normal purchase");
        app.investigations().resolve(analyst, alert, null);
        assertEquals(AlertStatus.FALSE_POSITIVE, app.investigations().alert(analyst, alert).outcome());
        assertEquals(5, app.investigations().steps(analyst, alert).size());
        assertTrue(ledgerIsConsistent());
    }

    @Test void twoParallelApprovalsMoveMoneyOnce() throws Exception {
        Session a = funded("90000");
        Session b = funded("100");
        long id = underReview(again(a), b);
        startCase(id);
        try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
            List<Callable<Boolean>> jobs = java.util.Collections.nCopies(6, () -> {
                try { app.transactions().decide(analyst, id, true, "Approve it"); return true; } catch (InvalidTransactionException e) { return false; }
            });
            long ok = 0;
            for (Future<Boolean> f : pool.invokeAll(jobs)) if (f.get()) ok++;
            assertEquals(1, ok);
        }
        money("57500.00", balance(a));
        assertTrue(ledgerIsConsistent());
    }

    /** Money is not reserved. If the customer spends it while the transaction waits, the approval must fail safely. */
    @Test void approvalChecksTheBalanceAgain() {
        Session a = funded("34500");
        Session b = funded("100");
        long id = underReview(again(a), b);
        Session s = again(a);
        app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "1400"));
        startCase(id);
        assertThrows(InvalidTransactionException.class, () -> app.transactions().decide(analyst, id, true, "Looks fine"));
        assertEquals(TransactionStatus.FAILED, app.transactions().details(analyst, id).transaction().status());
        money("30600.00", balance(a));
        assertTrue(ledgerIsConsistent());
    }

    @Test void rejectionAndConfirmedFraud() {
        Session a = funded("90000");
        Session b = funded("100");
        long id = underReview(again(a), b);
        long alert = app.investigations().queue(analyst, AlertFilter.none()).getFirst().id();
        assertThrows(InvalidTransactionException.class, () -> app.transactions().decide(analyst, id, false, "Too early"));   // nobody works on the case yet
        startCase(id);
        assertThrows(InvalidTransactionException.class, () -> app.investigations().conclude(analyst, alert, true, "Decide the payment first"));
        app.transactions().decide(analyst, id, false, "Customer did not send this");
        app.investigations().conclude(analyst, alert, true, "Stolen login");
        money("87500.00", balance(a));
        assertTrue(app.support().notifications(again(a), "FRAUD", true).stream().anyMatch(n -> n.title().equals("Investigation finished")));
        assertEquals(1, app.analytics().analyst(analyst).confirmed());
        money("30000.00", app.analytics().analyst(analyst).lossPrevented());
    }

    /** A customer with a history and one large transfer to a saved beneficiary: 30 points, verification needed. */
    private long waitingForCode(Session[] who) {
        Session a = funded("90000");
        Session b = funded("100");
        a = again(a);
        app.accounts().addBeneficiary(a, account(b).number(), "Friend");
        for (int i = 0; i < 5; i++) {
            transfer(a, b, "500");
            clock.advance(Duration.ofHours(30));
            a = again(a);
        }
        Transaction t = transfer(a, b, "5000").transaction();
        assertEquals(TransactionStatus.VERIFICATION_REQUIRED, t.status());
        assertNull(t.riskScore() == null ? null : app.transactions().details(a, t.id()).transaction().riskScore());   // customers never see the score
        who[0] = a;
        return t.id();
    }

    @Test void theRightCodeCompletesTheTransfer() {
        Session[] a = new Session[1];
        long id = waitingForCode(a);
        String code = app.transactions().issueCode(a[0], id);
        String stored = db.read(c -> Sql.one(c, r -> r.getString(1), "SELECT code_hash FROM verification_challenges").orElseThrow());
        assertFalse(stored.contains(code));
        assertEquals(TransactionStatus.APPROVED, app.transactions().confirm(a[0], id, code).transaction().status());
        money("82500.00", balance(a[0]));
        assertThrows(InvalidTransactionException.class, () -> app.transactions().confirm(a[0], id, code));
        money("82500.00", balance(a[0]));
    }

    @Test void threeWrongCodesRejectAndAlert() {
        Session[] a = new Session[1];
        long id = waitingForCode(a);
        String code = app.transactions().issueCode(a[0], id);
        String wrong = code.equals("111111") ? "222222" : "111111";
        for (int i = 0; i < 3; i++) assertThrows(AuthenticationException.class, () -> app.transactions().confirm(a[0], id, wrong));
        assertEquals(1, count("fraud_alerts"));
        assertThrows(InvalidTransactionException.class, () -> app.transactions().issueCode(a[0], id));
        money("87500.00", balance(a[0]));
    }

    @Test void codesExpireAndTransactionsCanBeCancelled() {
        Session[] a = new Session[1];
        long id = waitingForCode(a);
        String code = app.transactions().issueCode(a[0], id);
        clock.advance(Duration.ofMinutes(6));
        assertThrows(InvalidTransactionException.class, () -> app.transactions().confirm(a[0], id, code));
        app.transactions().cancel(a[0], id);
        assertThrows(InvalidTransactionException.class, () -> app.transactions().cancel(a[0], id));
        money("87500.00", balance(a[0]));
    }

    @Test void criticalTransactionsAreBlocked() {
        Session a = funded("90000");
        Session b = funded("100");
        Session s = again(a);
        for (int i = 0; i < 5; i++) {
            transfer(s, b, "500");
            clock.advance(Duration.ofHours(30));
            s = again(s);
        }
        for (int i = 0; i < 4; i++) assertThrows(AuthenticationException.class, () -> app.auth().login("customer1@example.com", "Wrong@123".toCharArray(), "New phone"));
        Transaction t = app.transactions().submit(s, new TransactionRequest(TransactionType.TRANSFER, account(s).id(), account(b).number(), new BigDecimal("40000"), PIN, null, "New phone", "Dubai", "k")).transaction();
        assertEquals(TransactionStatus.BLOCKED, t.status());
        assertEquals(100, t.riskScore());   // 110 points, capped
        money("87500.00", balance(s));
        assertEquals(1, app.investigations().myAlerts(s).size());
        assertEquals(0, app.investigations().myAlerts(s).getFirst().riskScore());
    }

    @Test void customersReportOwnTransactionsOnce() {
        Session a = funded("9000");
        Session b = funded("100");
        Session s = again(a);
        String reference = transfer(s, b, "700").transaction().reference();
        app.investigations().report(s, reference, "I do not know this receiver");
        assertThrows(ValidationException.class, () -> app.investigations().report(s, reference, "I do not know this receiver"));
        assertThrows(AuthorizationException.class, () -> app.investigations().report(b, reference, "I want to look at this"));
        assertEquals("CUSTOMER_REPORT", app.investigations().alerts(analyst, AlertFilter.none()).getFirst().source());
        assertEquals(1, app.support().complaints(admin, "OPEN", "").size());
    }

    @Test void theLaboratoryNeverTouchesRealData() {
        Session a = funded("9000");
        long transactions = count("transactions"), ledger = count("ledger_entries"), alerts = count("fraud_alerts"), notes = count("notifications");
        for (Scenario x : Scenario.values()) app.simulation().run(analyst, x.input(), true);
        assertEquals(10, count("simulation_records"));
        assertEquals(transactions, count("transactions"));
        assertEquals(ledger, count("ledger_entries"));
        assertEquals(alerts, count("fraud_alerts"));
        assertEquals(notes, count("notifications"));
        money("9000.00", balance(a));
        assertThrows(AuthorizationException.class, () -> app.simulation().run(a, Scenario.NORMAL.input(), true));
        assertEquals(10, app.simulation().reset(analyst));
        assertEquals(0, count("simulation_records"));
    }

    @Test void ruleAndSettingChangesWorkAtOnceAndAreAudited() {
        Session[] a = new Session[1];
        long id = waitingForCode(a);
        app.transactions().cancel(a[0], id);
        analyst = app.auth().login("analyst@example.com", PASSWORD, "Office desktop");
        admin = app.auth().login("admin@example.com", PASSWORD, "Office desktop");
        RuleConfig large = app.investigations().rules(analyst).getFirst();
        app.investigations().updateRule(analyst, large.id(), large.weight(), large.threshold(), large.windowMinutes(), false);
        Session friend = again(a[0]);
        String receiver = app.accounts().beneficiaries(friend, false).getFirst().accountNumber();
        assertEquals(TransactionStatus.APPROVED, app.transactions().submit(friend, new TransactionRequest(TransactionType.TRANSFER, account(friend).id(), receiver, new BigDecimal("5000"), PIN, null, "Personal laptop", "Chennai", "z")).transaction().status());
        assertThrows(ValidationException.class, () -> app.admin().updateSettings(admin, Map.of("risk.medium", new BigDecimal(70))));   // would be above "high"
        assertThrows(ValidationException.class, () -> app.admin().updateSettings(admin, Map.of("login.max_attempts", new BigDecimal(1))));
        app.admin().updateSettings(admin, Map.of("limit.per_transaction", new BigDecimal(4000)));
        assertThrows(TransactionLimitExceededException.class, () -> app.transactions().submit(friend, new TransactionRequest(TransactionType.TRANSFER, account(friend).id(), receiver, new BigDecimal("5000"), PIN, null, "Personal laptop", "Chennai", "y")));
        app.admin().updateSettings(admin, Map.of("limit.per_transaction", new BigDecimal(100000)));
        assertTrue(app.admin().auditLog(admin, "FRAUD_RULE_CHANGED", null, null, null, null, 0, 10).total() > 0);
        assertTrue(app.admin().auditLog(admin, "SETTING_CHANGED", "ADMIN", "SUCCESS", null, null, 0, 10).total() == 2);
    }

    @Test void allReportsAndDashboardsWork() throws Exception {
        Session a = funded("90000");
        Session b = funded("100");
        long id = underReview(again(a), b);
        startCase(id);
        Session s = again(a);
        LocalDate from = LocalDate.of(2026, 6, 1), to = LocalDate.of(2026, 6, 30);
        for (ReportType type : ReportType.values()) {
            Session by = type.needsAccount() ? s : List.of(type.roles()).contains(Role.ADMIN) ? admin : analyst;
            assertDoesNotThrow(() -> new com.bankguard.report.PdfReportWriter().write(app.reports().create(by, type, account(s).number(), from, to), new java.io.ByteArrayOutputStream()), type.name());
        }
        assertEquals("₹87,500.00", app.reports().create(s, ReportType.STATEMENT, account(s).number(), from, to).summary().getLast()[1]);
        CustomerDashboard d = app.analytics().customer(s);
        money("87500.00", d.balance());
        money("90000.00", d.deposits());
        assertEquals(1, d.pending());
        assertEquals(4, app.analytics().admin(admin).customers() + app.analytics().admin(admin).activeAccounts());
        assertEquals(6, app.analytics().analyst(analyst).evaluated());
        assertEquals(6, app.investigations().performance(analyst, from, to).stream().mapToLong(RulePerformance::evaluated).max().orElse(0));
    }

    @Test void supportCasesAreAnswered() {
        Session s = customer();
        app.support().complain(s, "SERVICE", "Card not delivered", "I have waited for two weeks now.");
        long id = app.support().complaints(admin, "OPEN", "card").getFirst().id();
        app.support().answer(admin, id, true, "We have sent it again.");
        assertEquals("RESOLVED", app.support().myComplaints(s).getFirst().status());
        assertThrows(ValidationException.class, () -> app.support().answer(admin, id, true, "Second answer"));
        assertTrue(app.support().unread(s) > 0);
        app.support().markAllRead(s);
        assertEquals(0, app.support().unread(s));
    }
}
