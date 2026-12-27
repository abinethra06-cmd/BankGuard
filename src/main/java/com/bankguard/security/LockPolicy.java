package com.bankguard.security;

import java.time.Duration;
import java.time.Instant;

/** Decides when too many failed logins or PIN entries lock the user. Pure logic, so it is easy to test. */
public record LockPolicy(int maxAttempts, Duration lockTime) {
    public record State(int failedAttempts, Instant lockedUntil) { }

    public static boolean isLocked(Instant lockedUntil, Instant now) { return lockedUntil != null && now.isBefore(lockedUntil); }

    /** New state after one more failure. A lock that has run out starts the counter again. */
    public State afterFailure(int failedAttempts, Instant lockedUntil, Instant now) {
        int attempts = (lockedUntil != null && !isLocked(lockedUntil, now) ? 0 : failedAttempts) + 1;
        return new State(attempts, attempts >= maxAttempts ? now.plus(lockTime) : null);
    }
}
