package com.bankguard.model;

import java.math.BigDecimal;
import java.time.Instant;

/** A saved run of the laboratory. */
public record SimulationRecord(long id, String scenario, BigDecimal amount, String input, int score, RiskCategory category,
                               String decision, String rules, Instant createdAt) {}
