package com.bankguard.dto;

import com.bankguard.model.AlertStatus;
import com.bankguard.model.RiskCategory;
import java.time.LocalDate;

/** Search values for fraud alerts. Null means: no filter. */
public record AlertFilter(String customer, RiskCategory category, AlertStatus status, LocalDate from, LocalDate to) {
    public static AlertFilter none() { return new AlertFilter(null, null, null, null, null); }
}
