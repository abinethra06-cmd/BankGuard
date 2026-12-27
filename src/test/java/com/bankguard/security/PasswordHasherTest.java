package com.bankguard.security;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {
    private final PasswordHasher hasher = new PasswordHasher(1000);

    @Test void acceptsTheRightPasswordOnly() {
        String h = hasher.hash("Demo@1234".toCharArray());
        assertTrue(hasher.verify("Demo@1234".toCharArray(), h));
        assertFalse(hasher.verify("Demo@1235".toCharArray(), h));
        assertFalse(hasher.verify("".toCharArray(), h));
        assertFalse(hasher.verify(null, h));
    }

    @Test void neverStoresPlainText() { assertFalse(hasher.hash("Demo@1234".toCharArray()).contains("Demo")); }

    @Test void equalPasswordsGetDifferentHashes() { assertNotEquals(hasher.hash("2580".toCharArray()), hasher.hash("2580".toCharArray())); }

    @Test void readsTheIterationsFromTheStoredHash() {
        String old = new PasswordHasher(500).hash("secret".toCharArray());
        assertTrue(hasher.verify("secret".toCharArray(), old));
    }

    @Test void refusesDamagedHashes() {
        assertFalse(hasher.verify("x".toCharArray(), null));
        assertFalse(hasher.verify("x".toCharArray(), "plain"));
    }
}
