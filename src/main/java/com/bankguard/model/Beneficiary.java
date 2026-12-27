package com.bankguard.model;

import java.time.Instant;

/** A saved receiver. Removed ones stay in the table as history. */
public record Beneficiary(long id, long customerId, long accountId, String accountNumber, String holderName, String nickname,
                          boolean active, Instant createdAt, Instant removedAt) {}
