package com.bankguard.model;

import java.time.Instant;

/** A login. Each customer, administrator and analyst has exactly one. */
public record User(long id, Role role, String fullName, String email, String passwordHash, boolean active,
                   int failedAttempts, Instant lockedUntil, Instant lastLoginAt, Instant createdAt) {
    /** Records print all fields by default. The hash must not reach a log. */
    @Override public String toString() { return "User[id=" + id + ", role=" + role + "]"; }
}
