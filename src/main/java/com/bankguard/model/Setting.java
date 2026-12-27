package com.bankguard.model;

import java.math.BigDecimal;

/** A number that the administrator can change within its allowed range. */
public record Setting(String key, BigDecimal value, String label, String category, BigDecimal min, BigDecimal max) {}
