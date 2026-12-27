package com.bankguard.dto;

import com.bankguard.model.AuditEntry;
import java.math.BigDecimal;
import java.util.List;

/** All numbers of the administrator dashboard. */
public record AdminDashboard(long customers, long accounts, long activeAccounts, long frozenAccounts, long pendingAccounts,
                             long transactions, BigDecimal value, long successful, long failed, long pending,
                             List<NamedValue> volume, List<NamedValue> accountStatus, List<NamedValue> registrations,
                             List<MonthValue> depositsWithdrawals, List<AuditEntry> recentAdmin, List<AuditEntry> recentAll) {}
