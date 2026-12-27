package com.bankguard.service;

import com.bankguard.config.SystemSettings;
import com.bankguard.exception.AccountFrozenException;
import com.bankguard.exception.AccountInactiveException;
import com.bankguard.exception.InsufficientBalanceException;
import com.bankguard.exception.InvalidAccountException;
import com.bankguard.exception.InvalidTransactionException;
import com.bankguard.exception.TransactionLimitExceededException;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import java.math.BigDecimal;

/** Rules that every transaction must pass before money moves. Pure logic without a database. */
public final class TransactionPolicy {
    private TransactionPolicy() { }

    public static void deposit(Account to, BigDecimal amount, SystemSettings settings) {
        usable(to, "The account");
        if (amount.compareTo(settings.maxDeposit()) > 0) throw new TransactionLimitExceededException("A deposit can be at most " + Money.format(settings.maxDeposit()) + ".");
    }

    /** @param sentToday approved money of the same type that already left the account today */
    public static void outgoing(TransactionType type, Account from, Account to, BigDecimal amount, BigDecimal sentToday, SystemSettings settings) {
        usable(from, "Your account");
        if (type == TransactionType.TRANSFER) {
            if (to == null) throw new InvalidAccountException("Choose a receiver.");
            if (to.id() == from.id()) throw new InvalidTransactionException("Sender and receiver are the same account.");
            // The sender does not learn why the other account is closed.
            if (to.status() != AccountStatus.ACTIVE) throw new InvalidAccountException("The receiving account cannot receive money at the moment.");
        }
        if (amount.compareTo(settings.perTransaction()) > 0) throw new TransactionLimitExceededException("One transaction can be at most " + Money.format(settings.perTransaction()) + ".");
        BigDecimal daily = type == TransactionType.WITHDRAWAL ? settings.dailyWithdrawal() : settings.dailyTransfer();
        if (sentToday.add(amount).compareTo(daily) > 0)
            throw new TransactionLimitExceededException("The daily limit is " + Money.format(daily) + ". You can still send " + Money.format(daily.subtract(sentToday).max(BigDecimal.ZERO)) + " today.");
        if (amount.compareTo(from.available()) > 0)
            throw new InsufficientBalanceException("Available are " + Money.format(from.available()) + ". The minimum balance of " + Money.format(from.minimumBalance()) + " must stay in the account.");
    }

    private static void usable(Account a, String name) {
        if (a.status() == AccountStatus.FROZEN) throw new AccountFrozenException(name + " is frozen. Send an unlock request from the page My accounts.");
        if (a.status() != AccountStatus.ACTIVE) throw new AccountInactiveException(name + " is " + Text.label(a.status()).toLowerCase() + " and cannot be used.");
    }
}
