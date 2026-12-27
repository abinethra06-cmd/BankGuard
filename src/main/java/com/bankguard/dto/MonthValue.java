package com.bankguard.dto;

import java.math.BigDecimal;
import java.time.YearMonth;

/** Two numbers of one month, for example deposits and spending. */
public record MonthValue(YearMonth month, BigDecimal first, BigDecimal second) {}
