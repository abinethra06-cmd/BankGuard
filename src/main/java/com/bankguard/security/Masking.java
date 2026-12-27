package com.bankguard.security;

/** Hides the middle of sensitive values on screens and in reports. */
public final class Masking {
    private Masking() { }

    public static String account(String number) { return number == null ? "–" : "XXXX XXXX " + number.substring(Math.max(0, number.length() - 4)); }

    public static String email(String email) {
        int at = email.indexOf('@');
        return at < 2 ? "***" + email.substring(Math.max(at, 0)) : email.charAt(0) + "***" + email.substring(at - 1);
    }

    public static String phone(String phone) { return "******" + phone.substring(Math.max(0, phone.length() - 4)); }
}
