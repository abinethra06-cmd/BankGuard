package com.bankguard.service;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.config.SystemSettings;
import com.bankguard.exception.AccountFrozenException;
import com.bankguard.exception.AccountInactiveException;
import com.bankguard.exception.InsufficientBalanceException;
import com.bankguard.exception.InvalidAccountException;
import com.bankguard.exception.InvalidTransactionException;
import com.bankguard.exception.TransactionLimitExceededException;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.AccountType;
import com.bankguard.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TransactionPolicyTest {
    private static final SystemSettings SETTINGS = new SystemSettings(Map.of("limit.per_transaction", new BigDecimal(100000), "limit.daily_withdrawal", new BigDecimal(50000),
            "limit.daily_transfer", new BigDecimal(200000), "limit.deposit", new BigDecimal(1000000)));

    private static Account account(long id, AccountStatus status, String balance) {
        return new Account(id, id, id, "Owner " + id, "50100000000" + id, AccountType.SAVINGS, status, new BigDecimal(balance), new BigDecimal("1000"), null, Instant.EPOCH);
    }

    private static void withdraw(Account from, String amount, String today) { TransactionPolicy.outgoing(TransactionType.WITHDRAWAL, from, null, new BigDecimal(amount), new BigDecimal(today), SETTINGS); }
    private static void transfer(Account from, Account to, String amount) { TransactionPolicy.outgoing(TransactionType.TRANSFER, from, to, new BigDecimal(amount), BigDecimal.ZERO, SETTINGS); }

    @Test void depositNeedsAnActiveAccountAndTheLimit() {
        assertDoesNotThrow(() -> TransactionPolicy.deposit(account(1, AccountStatus.ACTIVE, "0"), new BigDecimal(1000000), SETTINGS));
        assertThrows(TransactionLimitExceededException.class, () -> TransactionPolicy.deposit(account(1, AccountStatus.ACTIVE, "0"), new BigDecimal("1000000.01"), SETTINGS));
        assertThrows(AccountFrozenException.class, () -> TransactionPolicy.deposit(account(1, AccountStatus.FROZEN, "0"), BigDecimal.TEN, SETTINGS));
        assertThrows(AccountInactiveException.class, () -> TransactionPolicy.deposit(account(1, AccountStatus.PENDING, "0"), BigDecimal.TEN, SETTINGS));
    }

    @Test void theMinimumBalanceMustStay() {
        Account a = account(1, AccountStatus.ACTIVE, "5000");
        assertDoesNotThrow(() -> withdraw(a, "4000", "0"));
        assertThrows(InsufficientBalanceException.class, () -> withdraw(a, "4000.01", "0"));
    }

    @Test void dailyLimitCountsEarlierWithdrawals() {
        Account a = account(1, AccountStatus.ACTIVE, "900000");
        assertDoesNotThrow(() -> withdraw(a, "20000", "30000"));
        assertThrows(TransactionLimitExceededException.class, () -> withdraw(a, "20000.01", "30000"));
    }

    @Test void oneTransactionHasALimit() { assertThrows(TransactionLimitExceededException.class, () -> transfer(account(1, AccountStatus.ACTIVE, "900000"), account(2, AccountStatus.ACTIVE, "0"), "100000.01")); }

    @Test void transferNeedsTwoDifferentUsableAccounts() {
        Account a = account(1, AccountStatus.ACTIVE, "9000");
        assertDoesNotThrow(() -> transfer(a, account(2, AccountStatus.ACTIVE, "0"), "100"));
        assertThrows(InvalidTransactionException.class, () -> transfer(a, a, "100"));
        assertThrows(InvalidAccountException.class, () -> transfer(a, null, "100"));
        assertThrows(InvalidAccountException.class, () -> transfer(a, account(2, AccountStatus.FROZEN, "0"), "100"));
        assertThrows(AccountFrozenException.class, () -> transfer(account(1, AccountStatus.FROZEN, "9000"), account(2, AccountStatus.ACTIVE, "0"), "100"));
    }

    @Test void thePolicyIsNeverChangedByFloatingPointErrors() {
        Account a = new Account(1, 1, 1, "O", "501000000001", AccountType.SAVINGS, AccountStatus.ACTIVE, new BigDecimal("0.30"), BigDecimal.ZERO, null, Instant.EPOCH);
        assertDoesNotThrow(() -> withdraw(a, "0.30", "0"));   // with double, 0.1 + 0.2 is not 0.3
    }
}
