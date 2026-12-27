package com.bankguard.model;

import java.math.BigDecimal;
import java.time.Instant;

/** A bank account with the name of its owner. */
public record Account(long id, long customerId, long ownerUserId, String ownerName, String number, AccountType type, AccountStatus status,
                      BigDecimal balance, BigDecimal minimumBalance, String statusReason, Instant createdAt) {
    /** Money that can leave the account without going below the minimum balance. */
    public BigDecimal available() { return balance.subtract(minimumBalance).max(BigDecimal.ZERO); }
}
