package com.bankguard.exception;

/** The user's role or ownership does not allow this action. */
public class AuthorizationException extends BankGuardException {
    public AuthorizationException(String message) { super(message); }
}
