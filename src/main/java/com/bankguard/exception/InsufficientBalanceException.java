package com.bankguard.exception;

/** The account does not hold enough money. */
public class InsufficientBalanceException extends BankGuardException {
    public InsufficientBalanceException(String message) { super(message); }
}
