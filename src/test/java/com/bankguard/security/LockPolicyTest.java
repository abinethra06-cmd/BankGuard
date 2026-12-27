package com.bankguard.security;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LockPolicyTest {
    private static final Instant NOW = Instant.parse("2026-06-15T10:00:00Z");
    private final LockPolicy policy = new LockPolicy(5, Duration.ofMinutes(15));

    @Test void locksAfterTheFifthFailure() {
        assertNull(policy.afterFailure(3, null, NOW).lockedUntil());
        LockPolicy.State fifth = policy.afterFailure(4, null, NOW);
        assertEquals(5, fifth.failedAttempts());
        assertEquals(NOW.plusSeconds(900), fifth.lockedUntil());
    }

    @Test void startsAgainWhenTheLockHasRunOut() {
        LockPolicy.State next = policy.afterFailure(5, NOW.minusSeconds(1), NOW);
        assertEquals(1, next.failedAttempts());
        assertNull(next.lockedUntil());
    }

    @Test void theLockEndsExactlyOnTime() {
        assertTrue(LockPolicy.isLocked(NOW.plusSeconds(1), NOW));
        assertFalse(LockPolicy.isLocked(NOW, NOW));
        assertFalse(LockPolicy.isLocked(null, NOW));
    }

    @Test void hidesSensitiveValues() {
        assertEquals("XXXX XXXX 9012", Masking.account("501056789012"));
        assertEquals("******3210", Masking.phone("9876543210"));
        assertEquals("p***a@example.com", Masking.email("priya@example.com"));
    }
}
