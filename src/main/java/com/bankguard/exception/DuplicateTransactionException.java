package com.bankguard.exception;

/** The same request (idempotency key) was already processed. */
public class DuplicateTransactionException extends BankGuardException {
    public DuplicateTransactionException(String message) { super(message); }
}
