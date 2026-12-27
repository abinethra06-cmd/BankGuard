package com.bankguard.model;

import java.time.Instant;

/** One line of the audit log. There is no method anywhere to change or delete it. */
public record AuditEntry(long id, Long userId, String userName, String role, String action, String entityType, String entityId,
                         String result, String details, Instant createdAt) {}
