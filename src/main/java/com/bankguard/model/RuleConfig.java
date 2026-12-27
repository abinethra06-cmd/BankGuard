package com.bankguard.model;

import java.math.BigDecimal;

/** The settings of a fraud rule that an analyst can change. */
public record RuleConfig(String id, String name, String description, String thresholdLabel, int weight, BigDecimal threshold,
                         int windowMinutes, boolean enabled) {}
