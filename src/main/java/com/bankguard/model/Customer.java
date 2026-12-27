package com.bankguard.model;

import java.time.Instant;
import java.time.LocalDate;

/** Personal data of a customer, joined with the login and a few totals for lists. */
public record Customer(long id, long userId, String code, String fullName, String email, String phone, LocalDate dateOfBirth,
                       String address, String city, boolean active, Instant lockedUntil, Instant createdAt, int accountCount) {}
