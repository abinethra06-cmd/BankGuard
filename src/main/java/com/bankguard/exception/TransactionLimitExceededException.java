package com.bankguard.exception;

/** A configured limit would be exceeded. */
public class TransactionLimitExceededException extends BankGuardException {
    public TransactionLimitExceededException(String message) { super(message); }
}
