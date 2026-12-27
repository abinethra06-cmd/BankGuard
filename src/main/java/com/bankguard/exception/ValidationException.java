package com.bankguard.exception;

/** An input field is empty or has the wrong format. */
public class ValidationException extends BankGuardException {
    public ValidationException(String message) { super(message); }
}
