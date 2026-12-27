package com.bankguard.model;

import java.time.Instant;

/** A message from a customer to the bank. */
public record Complaint(long id, long customerId, long userId, String customerName, String reference, String category, String subject, String message,
                        String status, String response, Instant createdAt, Instant updatedAt) {}
