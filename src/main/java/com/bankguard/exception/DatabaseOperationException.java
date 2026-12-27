package com.bankguard.exception;

/** A database call failed. The cause is logged, and the user sees only the general message. */
public class DatabaseOperationException extends BankGuardException {
    public DatabaseOperationException(String message, Throwable cause) { super(message, cause); }
}
