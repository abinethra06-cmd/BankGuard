package com.bankguard.service;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.dto.RegistrationRequest;
import com.bankguard.dto.TransactionDetails;
import com.bankguard.dto.TransactionFilter;
import com.bankguard.dto.TransactionRequest;
import com.bankguard.exception.AccountFrozenException;
import com.bankguard.exception.AuthenticationException;
import com.bankguard.exception.AuthorizationException;
import com.bankguard.exception.BankGuardException;
import com.bankguard.exception.DatabaseOperationException;
import com.bankguard.exception.DuplicateTransactionException;
import com.bankguard.exception.InsufficientBalanceException;
import com.bankguard.exception.InvalidAccountException;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.AccountType;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.model.UnlockRequest;
import com.bankguard.report.ReportType;
import com.bankguard.repository.AccountRepository;
import com.bankguard.repository.Sql;
import com.bankguard.repository.UserRepository;
import com.bankguard.security.Session;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** Registration, login and all money movements on a real MySQL server. */
class BankingIT extends MySqlTestBase {
    @Test void connectsToMySql() { assertTrue(db.healthy()); }

    @Test void registrationCreatesCustomerAndPendingAccount() {
        Session s = customer();
        Account a = account(s);
        assertEquals(AccountStatus.PENDING, a.status());
        assertEquals(12, a.number().length());
        assertTrue(app.support().profile(s).code().startsWith("CUST"));
        String hash = db.read(c -> new UserRepository().findById(c, s.userId())).orElseThrow().passwordHash();
        assertTrue(hash.startsWith("pbkdf2$"));
    }

    @Test void emailAndPhoneAreUnique() {
        customer();
        assertThrows(ValidationException.class, () -> app.auth().register(new RegistrationRequest("Other Person", "CUSTOMER1@example.com", "9000000001", LocalDate.of(1990, 1, 1), "1 Test Street", "Chennai", AccountType.SAVINGS, PASSWORD, PASSWORD, PIN)));
        assertThrows(ValidationException.class, () -> app.auth().register(new RegistrationRequest("Other Person", "other@example.com", "9876510001", LocalDate.of(1990, 1, 1), "1 Test Street", "Chennai", AccountType.SAVINGS, PASSWORD, PASSWORD, PIN)));
        assertEquals(1, count("customers"));   // the second attempt was rolled back completely
        assertEquals(3, count("users"));
    }

    @Test void loginLocksAfterFiveFailuresAndOpensAgain() {
        Session s = customer();
        char[] wrong = "Wrong@123".toCharArray();
        for (int i = 0; i < 4; i++) assertThrows(AuthenticationException.class, () -> app.auth().login(s.email(), wrong, "Laptop"));
        AuthenticationException fifth = assertThrows(AuthenticationException.class, () -> app.auth().login(s.email(), wrong, "Laptop"));
        assertTrue(fifth.getMessage().contains("locked"));
        assertThrows(AuthenticationException.class, () -> app.auth().login(s.email(), PASSWORD, "Laptop"));   // even the right password
        clock.advance(Duration.ofMinutes(15));
        assertDoesNotThrow(() -> app.auth().login(s.email(), PASSWORD, "Laptop"));
    }

    @Test void adminUnlocksALoginAfterARequest() {
        Session s = customer();
        for (int i = 0; i < 5; i++) assertThrows(AuthenticationException.class, () -> app.auth().login(s.email(), "x".toCharArray(), "Laptop"));
        app.support().requestLoginUnlock(s.email(), "I forgot my new password");
        app.support().requestLoginUnlock("nobody@example.com", "This address does not exist");   // same answer, no entry
        UnlockRequest q = app.support().unlockRequests(admin, "PENDING").getFirst();
        app.support().decideUnlock(admin, q.id(), true);
        assertDoesNotThrow(() -> app.auth().login(s.email(), PASSWORD, "Laptop"));
        assertThrows(ValidationException.class, () -> app.support().decideUnlock(admin, q.id(), true));
        assertEquals(1, count("account_unlock_requests"));
    }

    @Test void passwordAndPinCanBeChanged() {
        Session s = funded("5000");
        char[] next = "Better@456".toCharArray();
        assertThrows(AuthenticationException.class, () -> app.auth().changePassword(s, "Wrong@123".toCharArray(), next, next));
        app.auth().changePassword(s, PASSWORD, next, next);
        assertThrows(AuthenticationException.class, () -> app.auth().login(s.email(), PASSWORD, "Laptop"));
        app.auth().changePin(s, next, "7391".toCharArray(), "7391".toCharArray());
        assertThrows(AuthenticationException.class, () -> app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "100")));   // old PIN
    }

    @Test void fiveWrongPinsLockThePin() {
        Session s = funded("5000");
        TransactionRequest wrong = new TransactionRequest(TransactionType.WITHDRAWAL, account(s).id(), null, BigDecimal.TEN, "9999".toCharArray(), null, "Personal laptop", "Chennai", "k");
        for (int i = 0; i < 5; i++) assertThrows(AuthenticationException.class, () -> app.transactions().submit(s, wrong));
        assertThrows(AuthenticationException.class, () -> app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "100")));
        money("5000.00", balance(s));
    }

    @Test void depositAndWithdrawalChangeBalanceAndLedger() {
        Session s = funded("5000");
        app.transactions().submit(s, request(TransactionType.DEPOSIT, s, null, "250.75"));
        TransactionDetails d = app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "1000.25"));
        assertEquals(TransactionStatus.APPROVED, d.transaction().status());
        money("4250.50", balance(s));
        assertEquals(3, count("ledger_entries"));
        assertTrue(ledgerIsConsistent());
    }

    @Test void transferMovesMoneyOnBothSides() {
        Session a = funded("9000");
        Session b = funded("100");
        Session from = again(a);
        TransactionDetails d = transfer(from, b, "2500.50");
        assertEquals(TransactionStatus.APPROVED, d.transaction().status());
        money("6499.50", balance(a));
        money("2600.50", balance(b));
        assertTrue(ledgerIsConsistent());
        assertTrue(app.support().notifications(again(b), null, true).stream().anyMatch(n -> n.title().equals("Money received")));
    }

    @Test void insufficientBalanceIsRecordedAsFailed() {
        Session s = funded("5000");
        assertThrows(InsufficientBalanceException.class, () -> app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "4000.01")));
        money("5000.00", balance(s));
        Transaction t = app.transactions().history(s, null, TransactionFilter.none(), 0, 10).rows().getFirst();
        assertEquals(TransactionStatus.FAILED, t.status());
        assertTrue(ledgerIsConsistent());
    }

    @Test void frozenAccountsCannotPayAndCanBeUnlocked() {
        Session s = funded("5000");
        app.accounts().changeStatus(admin, account(s).id(), AccountStatus.FROZEN, "Unusual activity");
        assertThrows(AccountFrozenException.class, () -> app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "100")));
        app.support().requestAccountUnlock(s, account(s).id(), "Please check my account again");
        assertThrows(ValidationException.class, () -> app.support().requestAccountUnlock(s, account(s).id(), "Please check my account again"));
        app.support().decideUnlock(admin, app.support().unlockRequests(admin, "PENDING").getFirst().id(), true);
        assertEquals(TransactionStatus.APPROVED, app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "100")).transaction().status());
    }

    @Test void theSameKeyNeverPaysTwice() {
        Session s = funded("5000");
        app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "100", "same-key"));
        assertThrows(DuplicateTransactionException.class, () -> app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "100", "same-key")));
        money("4900.00", balance(s));
    }

    @Test void doubleClickAtTheSameMomentPaysOnce() throws Exception {
        Session s = funded("5000");
        int ok = together(8, i -> { app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "100", "double-click")); return true; });
        assertEquals(1, ok);
        money("4900.00", balance(s));
    }

    /** The second half of a transfer fails. The first half must disappear too. */
    @Test void aFailureInTheMiddleRollsEverythingBack() {
        Session a = funded("9000");
        Session b = funded("100");
        AccountRepository accounts = new AccountRepository();
        long transaction = db.read(c -> Sql.number(c, "SELECT MIN(id) FROM transactions"));
        assertThrows(IllegalStateException.class, () -> db.inTransaction(c -> {
            accounts.post(c, accounts.lock(c, account(a).id()), transaction, "DEBIT", new BigDecimal("500.00"), clock.instant());
            throw new IllegalStateException("Power failure before the credit");
        }));
        money("9000.00", balance(a));
        money("100.00", balance(b));
        assertTrue(ledgerIsConsistent());
    }

    @Test void theDatabaseItselfRefusesNegativeBalances() {
        Session s = funded("5000");
        assertThrows(DatabaseOperationException.class, () -> db.inTransaction(c -> Sql.update(c, "UPDATE accounts SET balance = -1 WHERE id = ?", account(s).id())));
        money("5000.00", balance(s));
    }

    /** Twenty threads try to spend ₹1,000 each from ₹5,000 with a minimum balance of ₹1,000: exactly four may win. */
    @Test void parallelWithdrawalsNeverOverdraw() throws Exception {
        db.inTransaction(c -> Sql.update(c, "UPDATE fraud_rules SET enabled = FALSE"));
        Session s = funded("5000");
        int ok = together(20, i -> { app.transactions().submit(s, request(TransactionType.WITHDRAWAL, s, null, "1000")); return true; });
        assertEquals(4, ok);
        money("1000.00", balance(s));
        assertTrue(ledgerIsConsistent());
    }

    /** Transfers in both directions at the same time are the classic deadlock. The fixed lock order prevents it. */
    @Test void oppositeTransfersDoNotDeadlock() throws Exception {
        db.inTransaction(c -> Sql.update(c, "UPDATE fraud_rules SET enabled = FALSE"));
        Session first = funded("50000");
        Session b = funded("50000");
        Session a = again(first);
        int ok = together(40, i -> { transfer(i % 2 == 0 ? a : b, i % 2 == 0 ? b : a, "100"); return true; });
        assertEquals(40, ok);
        money("50000.00", balance(a));
        money("50000.00", balance(b));
        assertTrue(ledgerIsConsistent());
    }

    /** Starts all tasks at the same moment and counts the successful ones. */
    private static int together(int n, Function<Integer, Boolean> task) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(n)) {
            java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
            List<Future<Boolean>> all = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int number = i;
                all.add(pool.submit(() -> {
                    start.await();
                    try { return task.apply(number); } catch (BankGuardException e) {
                        if (e instanceof DatabaseOperationException) throw e;
                        return false;
                    }
                }));
            }
            start.countDown();
            int ok = 0;
            for (Future<Boolean> f : all) if (f.get(60, TimeUnit.SECONDS)) ok++;
            return ok;
        }
    }

    @Test void beneficiariesCanBeAddedAndRemoved() {
        Session a = funded("9000");
        Session b = funded("100");
        Session s = again(a);
        app.accounts().addBeneficiary(s, account(b).number(), "Flat rent");
        assertThrows(ValidationException.class, () -> app.accounts().addBeneficiary(s, account(b).number(), "Again"));
        assertThrows(InvalidAccountException.class, () -> app.accounts().addBeneficiary(s, account(s).number(), "Me"));
        long id = app.accounts().beneficiaries(s, false).getFirst().id();
        assertThrows(AuthorizationException.class, () -> app.accounts().removeBeneficiary(b, id));
        app.accounts().removeBeneficiary(s, id);
        assertTrue(app.accounts().beneficiaries(s, false).isEmpty());
        assertEquals(1, app.accounts().beneficiaries(s, true).size());   // the history stays
    }

    @Test void customersCannotReachForeignDataOrStaffFunctions() {
        Session a = funded("9000");
        Session b = funded("9000");
        long foreign = app.transactions().history(b, null, TransactionFilter.none(), 0, 1).rows().getFirst().id();
        Session s = again(a);
        assertThrows(AuthorizationException.class, () -> app.transactions().details(s, foreign));
        assertThrows(AuthorizationException.class, () -> app.transactions().submit(s, new TransactionRequest(TransactionType.DEPOSIT, account(b).id(), null, BigDecimal.TEN, null, null, "Personal laptop", "Chennai", "x")));
        assertThrows(AuthorizationException.class, () -> app.reports().create(s, ReportType.STATEMENT, account(b).number(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)));
        assertThrows(AuthorizationException.class, () -> app.admin().customers(s, "", null, 0, 10));
        assertThrows(AuthorizationException.class, () -> app.admin().auditLog(s, "", null, null, null, null, 0, 10));
        assertThrows(AuthorizationException.class, () -> app.accounts().changeStatus(s, account(s).id(), AccountStatus.ACTIVE, null));
        assertThrows(AuthorizationException.class, () -> app.investigations().rules(s));
        assertThrows(AuthorizationException.class, () -> app.transactions().all(s, TransactionFilter.none(), 0, 10));
        assertThrows(AuthorizationException.class, () -> app.investigations().rules(admin));
        assertThrows(AuthorizationException.class, () -> app.admin().settings(analyst));
        assertEquals(1, app.transactions().history(s, null, TransactionFilter.none(), 0, 50).total());
    }

    @Test void searchTextIsNotExecutedAsSql() {
        Session s = funded("5000");
        TransactionFilter f = new TransactionFilter("' OR 1=1; DROP TABLE users; --", null, null, null, null, null, null, null, TransactionFilter.Sort.NEWEST);
        assertEquals(0, app.transactions().history(s, null, f, 0, 10).total());
        assertTrue(count("users") > 0);
    }
}
