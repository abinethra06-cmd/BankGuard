package com.bankguard.model;

import java.math.BigDecimal;
import java.time.Instant;

/** One line of the append-only ledger, as shown in a statement. */
public record LedgerEntry(long id, long accountId, String entryType, BigDecimal amount, BigDecimal balanceAfter, Instant createdAt,
                          String reference, TransactionType type, String description, String counterparty) {}
