package com.bankguard.exception;

/** The request breaks a transaction rule, for example a wrong amount or state. */
public class InvalidTransactionException extends BankGuardException {
    public InvalidTransactionException(String message) { super(message); }
}
