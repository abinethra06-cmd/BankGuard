package com.bankguard.validation;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.dto.RegistrationRequest;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.AccountType;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValidatorTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);

    private static RegistrationRequest form(String name, String email, String phone, LocalDate born, String password, String pin) {
        return new RegistrationRequest(name, email, phone, born, "12 Lake Road", "Chennai", AccountType.SAVINGS, password.toCharArray(), password.toCharArray(), pin.toCharArray());
    }

    @Test void acceptsACompleteRegistration() {
        assertDoesNotThrow(() -> Validator.registration(form("Anita D'Souza", "anita@example.com", "+91 98765 43210", LocalDate.of(2000, 1, 1), "Strong@123", "2580"), TODAY));
    }

    @Test void refusesIncompleteRegistrations() {
        LocalDate born = LocalDate.of(2000, 1, 1);
        assertThrows(ValidationException.class, () -> Validator.registration(form("", "a@example.com", "9876543210", born, "Strong@123", "2580"), TODAY));
        assertThrows(ValidationException.class, () -> Validator.registration(form("Anita", "wrong", "9876543210", born, "Strong@123", "2580"), TODAY));
        assertThrows(ValidationException.class, () -> Validator.registration(form("Anita", "a@example.com", "12345", born, "Strong@123", "2580"), TODAY));
        assertThrows(ValidationException.class, () -> Validator.registration(form("Anita", "a@example.com", "9876543210", TODAY.minusYears(17), "Strong@123", "2580"), TODAY));
        assertThrows(ValidationException.class, () -> Validator.registration(form("Anita", "a@example.com", "9876543210", born, "weak", "2580"), TODAY));
        assertThrows(ValidationException.class, () -> Validator.registration(form("Anita", "a@example.com", "9876543210", born, "Strong@123", "1234"), TODAY));
    }

    @Test void adulthoodStartsOnTheBirthday() {
        assertDoesNotThrow(() -> Validator.birthDate(TODAY.minusYears(18), TODAY));
        assertThrows(ValidationException.class, () -> Validator.birthDate(TODAY.minusYears(18).plusDays(1), TODAY));
    }

    @ParameterizedTest @ValueSource(strings = {"a@b", "a b@example.com", "@example.com", "a@example.", "a@.com"})
    void refusesWrongEmails(String email) { assertThrows(ValidationException.class, () -> Validator.email(email)); }

    @Test void normalisesInput() {
        assertEquals("user@example.com", Validator.email(" User@Example.com "));
        assertEquals("9876543210", Validator.phone("+91 98765-43210"));
        assertEquals("501012345678", Validator.accountNumber("5010 1234 5678"));
    }

    @Test void namesTheMissingPasswordRules() {
        assertEquals(List.of("8 characters", "a capital letter", "a number", "a special character"), Validator.passwordProblems("abc".toCharArray()));
        assertTrue(Validator.passwordProblems("Strong@123".toCharArray()).isEmpty());
    }

    @Test void bothPasswordsMustMatch() { assertThrows(ValidationException.class, () -> Validator.password("Strong@123".toCharArray(), "Strong@124".toCharArray())); }

    @ParameterizedTest @ValueSource(strings = {"1111", "1234", "4321", "123", "12345", "12a4", ""})
    void refusesWeakPins(String pin) { assertThrows(ValidationException.class, () -> Validator.pin(pin.toCharArray())); }
}
