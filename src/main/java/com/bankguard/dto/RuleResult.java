package com.bankguard.dto;

/** The answer of one rule for one transaction. */
public record RuleResult(String ruleId, String ruleName, boolean triggered, int contribution, String explanation) {}
