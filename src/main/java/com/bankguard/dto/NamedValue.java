package com.bankguard.dto;

import java.math.BigDecimal;

/** A label with a number, for example one bar of a chart. */
public record NamedValue(String name, BigDecimal value) {}
