package com.bankguard.exception;

/** The account does not exist or cannot be used here. */
public class InvalidAccountException extends BankGuardException {
    public InvalidAccountException(String message) { super(message); }
}
