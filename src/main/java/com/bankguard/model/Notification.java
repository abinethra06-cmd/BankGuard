package com.bankguard.model;

import java.time.Instant;

/** A message inside the application. */
public record Notification(long id, long userId, String category, String title, String message, boolean read, Instant createdAt) {}
