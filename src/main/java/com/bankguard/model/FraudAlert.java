package com.bankguard.model;

import java.math.BigDecimal;
import java.time.Instant;

/** A suspicious transaction that an analyst must check. */
public record FraudAlert(long id, long transactionId, String reference, String source, TransactionType type, BigDecimal amount, long customerId,
                         String customerName, String customerCode, int riskScore, RiskCategory category, AlertStatus status, AlertStatus outcome,
                         Long assignedTo, String analystName, TransactionStatus transactionStatus, Instant createdAt, Instant resolvedAt) {}
