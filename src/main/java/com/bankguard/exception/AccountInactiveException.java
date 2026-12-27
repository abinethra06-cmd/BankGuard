package com.bankguard.exception;

/** The account is not active (pending, rejected or deactivated). */
public class AccountInactiveException extends BankGuardException {
    public AccountInactiveException(String message) { super(message); }
}
