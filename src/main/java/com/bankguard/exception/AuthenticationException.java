package com.bankguard.exception;

/** Wrong login data, wrong PIN, a lock or an ended session. */
public class AuthenticationException extends BankGuardException {
    public AuthenticationException(String message) { super(message); }
}
