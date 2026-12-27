package com.bankguard.model;

import java.time.Instant;

/** One step or note of an investigation. */
public record InvestigationRecord(long id, String analystName, String action, String note, Instant createdAt) {}
