package com.bankguard.exception;

/** Parent of all expected problems. The message is written for the user and never contains secrets. */
public abstract class BankGuardException extends RuntimeException {
    protected BankGuardException(String message) { super(message); }
    protected BankGuardException(String message, Throwable cause) { super(message, cause); }
}
