package com.bankguard.dto;

import com.bankguard.model.TransactionType;
import java.math.BigDecimal;

/** What the customer entered. The idempotency key is new for each form, so a double click cannot pay twice. */
public record TransactionRequest(TransactionType type, long accountId, String receiverNumber, BigDecimal amount, char[] pin,
                                 String description, String device, String location, String idempotencyKey) {
    @Override public String toString() { return "TransactionRequest[" + type + ", " + idempotencyKey + "]"; }
}
