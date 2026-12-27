package com.bankguard.dto;

import com.bankguard.model.AccountType;
import java.time.LocalDate;

/** The registration form. Passwords arrive as char[] so that they can be wiped. */
public record RegistrationRequest(String fullName, String email, String phone, LocalDate dateOfBirth, String address, String city,
                                  AccountType accountType, char[] password, char[] confirmPassword, char[] pin) {
    @Override public String toString() { return "RegistrationRequest[" + email + "]"; }
}
