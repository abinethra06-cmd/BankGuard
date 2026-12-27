package com.bankguard.dto;

/** How often a rule fired and how the investigations ended. */
public record RulePerformance(String ruleId, String name, long evaluated, long triggered, long confirmed, long falsePositives) {}
