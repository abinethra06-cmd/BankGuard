package com.bankguard.util;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.exception.ValidationException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {
    @ParameterizedTest @CsvSource(delimiter = '|', value = {"0|₹0.00", "999.5|₹999.50", "1000|₹1,000.00", "100000|₹1,00,000.00", "12345678.9|₹1,23,45,678.90", "-1500|-₹1,500.00"})
    void usesIndianGrouping(String amount, String expected) { assertEquals(expected, Money.format(new BigDecimal(amount))); }

    @Test void readsUserInput() {
        assertEquals(new BigDecimal("125000.50"), Money.parse("₹1,25,000.50"));
        assertEquals(new BigDecimal("500.00"), Money.parse(" 500 "));
    }

    @ParameterizedTest @ValueSource(strings = {"", "0", "0.00", "-5", "abc", "1.234", "1e5", "1 2"})
    void refusesInvalidAmounts(String text) { assertThrows(ValidationException.class, () -> Money.parse(text)); }

    @Test void shortensLargeAmounts() {
        assertEquals("₹2.50 L", Money.compact(new BigDecimal("250000")));
        assertEquals("₹1.20 Cr", Money.compact(new BigDecimal("12000000")));
        assertEquals("₹9,500", Money.compact(new BigDecimal("9500")));
    }

    @Test void searchTextCannotContainWildcards() { assertEquals("%50!%!_!!%", Text.like("50%_!")); }
}
