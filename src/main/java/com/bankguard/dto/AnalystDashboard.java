package com.bankguard.dto;

import com.bankguard.model.FraudAlert;
import java.math.BigDecimal;
import java.util.List;

/** All numbers of the fraud dashboard. lossPrevented is a simulated estimate. */
public record AnalystDashboard(long evaluated, long suspicious, long blocked, long pendingInvestigations, long confirmed,
                               long falsePositives, BigDecimal averageScore, long critical, BigDecimal lossPrevented,
                               List<NamedValue> riskDistribution, List<MonthValue> trend, List<NamedValue> topRules,
                               List<NamedValue> scoreBands, List<NamedValue> riskyCustomers, List<FraudAlert> recent) {}
