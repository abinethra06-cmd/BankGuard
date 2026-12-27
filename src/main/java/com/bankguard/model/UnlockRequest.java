package com.bankguard.model;

import java.time.Instant;

/** A request to open a locked login or a frozen account. */
public record UnlockRequest(long id, long userId, String userName, String email, Long accountId, String accountNumber, String type, String reason,
                            String status, Instant createdAt) {}
