package com.bankguard.validation;

import com.bankguard.dto.RegistrationRequest;
import com.bankguard.exception.ValidationException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/** Checks input before anything reaches the database. */
public final class Validator {
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");
    private static final Pattern PHONE = Pattern.compile("[6-9]\\d{9}");
    private static final Pattern NAME = Pattern.compile("[\\p{L}][\\p{L} .'-]{1,99}");

    private Validator() { }

    public static String text(String value, String field, int min, int max) {
        String v = value == null ? "" : value.strip();
        if (v.isEmpty()) throw new ValidationException(field + " is required.");
        if (v.length() < min) throw new ValidationException(field + " needs at least " + min + " characters.");
        if (v.length() > max) throw new ValidationException(field + " can have at most " + max + " characters.");
        return v;
    }

    /** Same check without a minimum length (method overloading). */
    public static String text(String value, String field, int max) { return text(value, field, 1, max); }

    public static String name(String value) {
        String v = text(value, "Full name", 2, 100);
        if (!NAME.matcher(v).matches()) throw new ValidationException("The full name may contain letters, spaces, dots, hyphens and apostrophes.");
        return v;
    }

    public static String email(String value) {
        String v = text(value, "Email", 190).toLowerCase();
        if (!EMAIL.matcher(v).matches()) throw new ValidationException("Enter a valid email address, for example name@example.com.");
        return v;
    }

    /** Indian mobile number: 10 digits, starting with 6 to 9. +91 is removed. */
    public static String phone(String value) {
        String v = text(value, "Phone number", 20).replaceAll("[\\s-]", "").replaceFirst("^(\\+91|0)(?=\\d{10}$)", "");
        if (!PHONE.matcher(v).matches()) throw new ValidationException("Enter a 10-digit mobile number that starts with 6, 7, 8 or 9.");
        return v;
    }

    /** Returns the password rules that are not met yet. An empty list means: strong enough. */
    public static List<String> passwordProblems(char[] password) {
        String p = password == null ? "" : new String(password);
        List<String> missing = new ArrayList<>();
        if (p.length() < 8) missing.add("8 characters");
        if (p.chars().noneMatch(Character::isUpperCase)) missing.add("a capital letter");
        if (p.chars().noneMatch(Character::isLowerCase)) missing.add("a small letter");
        if (p.chars().noneMatch(Character::isDigit)) missing.add("a number");
        if (p.chars().allMatch(Character::isLetterOrDigit)) missing.add("a special character");
        if (p.length() > 128) missing.add("no more than 128 characters");
        return missing;
    }

    public static void password(char[] password, char[] confirmation) {
        List<String> missing = passwordProblems(password);
        if (!missing.isEmpty()) throw new ValidationException("The password still needs: " + String.join(", ", missing) + ".");
        if (!Arrays.equals(password, confirmation)) throw new ValidationException("The two passwords are not the same.");
    }

    public static void pin(char[] pin) {
        String p = pin == null ? "" : new String(pin);
        if (!p.matches("\\d{4}")) throw new ValidationException("The transaction PIN must have exactly 4 digits.");
        if (p.chars().distinct().count() == 1 || "0123456789".contains(p) || "9876543210".contains(p))
            throw new ValidationException("Choose a PIN that is harder to guess (not 1111 or 1234).");
    }

    public static String accountNumber(String value) {
        String v = text(value, "Account number", 20).replaceAll("\\s", "");
        if (!v.matches("\\d{12}")) throw new ValidationException("An account number has 12 digits.");
        return v;
    }

    public static void birthDate(LocalDate date, LocalDate today) {
        if (date == null) throw new ValidationException("Date of birth is required.");
        if (date.isAfter(today.minusYears(18))) throw new ValidationException("You must be at least 18 years old to register.");
        if (date.isBefore(today.minusYears(120))) throw new ValidationException("Check the date of birth.");
    }

    public static void registration(RegistrationRequest r, LocalDate today) {
        name(r.fullName());
        email(r.email());
        phone(r.phone());
        birthDate(r.dateOfBirth(), today);
        text(r.address(), "Address", 5, 250);
        text(r.city(), "City", 2, 80);
        if (r.accountType() == null) throw new ValidationException("Choose an account type.");
        password(r.password(), r.confirmPassword());
        pin(r.pin());
    }
}
