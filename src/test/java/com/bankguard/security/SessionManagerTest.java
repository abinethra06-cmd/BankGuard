package com.bankguard.security;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.TestClock;
import com.bankguard.exception.AuthenticationException;
import com.bankguard.exception.AuthorizationException;
import com.bankguard.model.Role;
import com.bankguard.model.User;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class SessionManagerTest {
    private final TestClock clock = TestClock.at("2026-06-15T10:00");
    private final SessionManager sessions = new SessionManager(clock);

    private Session open(Role role, Long customerId) { return sessions.open(new User(7, role, "Test User", "t@example.com", "hash", true, 0, null, null, clock.instant()), customerId, "Laptop"); }

    @Test void allowsOnlyTheListedRoles() {
        Session customer = open(Role.CUSTOMER, 3L);
        assertDoesNotThrow(() -> sessions.require(customer, Role.CUSTOMER));
        assertThrows(AuthorizationException.class, () -> sessions.require(customer, Role.ADMIN));
        assertThrows(AuthorizationException.class, () -> sessions.require(customer, Role.ANALYST, Role.ADMIN));
    }

    @Test void customersReachOnlyTheirOwnRecords() {
        Session customer = open(Role.CUSTOMER, 3L);
        assertDoesNotThrow(() -> sessions.requireOwner(customer, 3));
        assertThrows(AuthorizationException.class, () -> sessions.requireOwner(customer, 4));
        assertThrows(AuthorizationException.class, () -> sessions.requireOwner(open(Role.ADMIN, null), 3));
    }

    @Test void endsAfterInactivity() {
        sessions.setTimeout(Duration.ofMinutes(10));
        Session s = open(Role.ADMIN, null);
        clock.advance(Duration.ofMinutes(9));
        sessions.touch(s);
        clock.advance(Duration.ofMinutes(9));
        assertTrue(sessions.isActive(s));
        clock.advance(Duration.ofMinutes(1));
        assertFalse(sessions.isActive(s));
        sessions.touch(s);   // activity cannot bring an ended session back
        assertThrows(AuthenticationException.class, () -> sessions.require(s, Role.ADMIN));
    }

    @Test void logoutEndsTheSession() {
        Session s = open(Role.ADMIN, null);
        sessions.close(s);
        assertThrows(AuthenticationException.class, () -> sessions.require(s, Role.ADMIN));
        assertThrows(AuthenticationException.class, () -> sessions.require(null, Role.ADMIN));
    }
}
