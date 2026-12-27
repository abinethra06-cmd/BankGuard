package com.bankguard.exception;

/** The account is frozen. */
public class AccountFrozenException extends BankGuardException {
    public AccountFrozenException(String message) { super(message); }
}
