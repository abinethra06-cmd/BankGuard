package com.bankguard.dto;

import java.math.BigDecimal;
import java.util.List;

/** Habits of one customer, for the investigation screen. */
public record CustomerPattern(long transactions, BigDecimal averageAmount, BigDecimal largestAmount, List<NamedValue> locations,
                              List<NamedValue> hours, long alerts, long confirmedFraud) {}
