package com.bankguard.report;

import com.bankguard.model.Role;
import java.util.Arrays;
import java.util.List;

/** All reports with the roles that may create them. */
public enum ReportType {
    STATEMENT("Customer bank statement", Role.CUSTOMER, Role.ADMIN),
    DAILY("Daily transaction report", Role.ADMIN),
    MONTHLY("Monthly transaction report", Role.ADMIN),
    ACCOUNT_ACTIVITY("Account activity report", Role.CUSTOMER, Role.ADMIN),
    SUSPICIOUS("Suspicious transaction report", Role.ANALYST),
    INVESTIGATION("Fraud investigation report", Role.ANALYST),
    RULE_PERFORMANCE("Fraud rule performance report", Role.ANALYST),
    ADMIN_SUMMARY("Administrative summary report", Role.ADMIN);

    private final String title;
    private final Role[] roles;

    ReportType(String title, Role... roles) { this.title = title; this.roles = roles; }

    public String title() { return title; }
    public Role[] roles() { return roles.clone(); }
    public boolean needsAccount() { return this == STATEMENT || this == ACCOUNT_ACTIVITY; }

    public static List<ReportType> forRole(Role role) { return Arrays.stream(values()).filter(t -> List.of(t.roles).contains(role)).toList(); }

    @Override public String toString() { return title; }
}
