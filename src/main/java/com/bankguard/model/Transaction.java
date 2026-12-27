package com.bankguard.model;

import java.math.BigDecimal;
import java.time.Instant;

/** One transaction with the account numbers and names of both sides. Fields that do not apply are null. */
public record Transaction(long id, String reference, TransactionType type, BigDecimal amount, Long senderId, String senderNumber, String senderName,
                          Long receiverId, String receiverNumber, String receiverName, long initiatedBy, TransactionStatus status,
                          Integer riskScore, RiskCategory riskCategory, String explanation, String description, String failureReason,
                          String device, String location, Instant createdAt, Instant completedAt) {}
