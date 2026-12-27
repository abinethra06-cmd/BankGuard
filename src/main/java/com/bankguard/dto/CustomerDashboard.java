package com.bankguard.dto;

import com.bankguard.model.Transaction;
import java.math.BigDecimal;
import java.util.List;

/** All numbers of the customer dashboard. */
public record CustomerDashboard(BigDecimal balance, BigDecimal deposits, BigDecimal withdrawals, BigDecimal monthlySpending,
                                long beneficiaries, long pending, long fraudAlerts, long unread,
                                List<MonthValue> incomeExpenses, List<NamedValue> transactionTrend, List<NamedValue> spending, List<Transaction> recent) {}
