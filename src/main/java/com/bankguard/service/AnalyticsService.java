package com.bankguard.service;

import com.bankguard.dto.AdminDashboard;
import com.bankguard.dto.AlertFilter;
import com.bankguard.dto.AnalystDashboard;
import com.bankguard.dto.CustomerDashboard;
import com.bankguard.dto.TransactionFilter;
import com.bankguard.model.Role;
import com.bankguard.security.Session;
import com.bankguard.util.Dates;
import java.time.Instant;

/** Dashboard numbers. Every value comes from MySQL at the moment of the call. */
public final class AnalyticsService {
    private static final String OWN_OUT = " FROM transactions t JOIN accounts a ON a.id = t.sender_account_id WHERE a.customer_id = ? ";
    private final ServiceContext x;

    public AnalyticsService(ServiceContext x) { this.x = x; }

    /** First day of the month, five months back: the charts show six months. */
    private Instant chartStart() { return Dates.startOfDay(Dates.date(x.now()).withDayOfMonth(1).minusMonths(5)); }

    public CustomerDashboard customer(Session s) {
        x.sessions().require(s, Role.CUSTOMER);
        long id = s.customerId();
        Instant month = Dates.startOfDay(Dates.date(x.now()).withDayOfMonth(1));
        return x.db().read(c -> new CustomerDashboard(
                x.analytics().sum(c, "SELECT COALESCE(SUM(balance), 0) FROM accounts WHERE customer_id = ?", id),
                x.analytics().sum(c, "SELECT COALESCE(SUM(t.amount), 0) FROM transactions t JOIN accounts a ON a.id = t.receiver_account_id WHERE a.customer_id = ? AND t.transaction_type = 'DEPOSIT' AND t.status = 'APPROVED'", id),
                x.analytics().sum(c, "SELECT COALESCE(SUM(t.amount), 0)" + OWN_OUT + "AND t.transaction_type = 'WITHDRAWAL' AND t.status = 'APPROVED'", id),
                x.analytics().sum(c, "SELECT COALESCE(SUM(t.amount), 0)" + OWN_OUT + "AND t.status = 'APPROVED' AND t.completed_at >= ?", id, month),
                x.analytics().count(c, "SELECT COUNT(*) FROM beneficiaries WHERE customer_id = ? AND active", id),
                x.analytics().count(c, "SELECT COUNT(*)" + OWN_OUT + "AND t.status IN ('VERIFICATION_REQUIRED', 'PENDING_REVIEW')", id),
                x.fraud().alerts(c, id, AlertFilter.none(), false, 1000).size(),
                x.system().unread(c, s.userId()),
                x.analytics().incomeExpenses(c, id, chartStart()), x.analytics().customerTrend(c, id, chartStart()), x.analytics().spending(c, id, chartStart()),
                x.transactions().search(c, id, null, TransactionFilter.none(), 0, 8).rows()));
    }

    public AdminDashboard admin(Session s) {
        x.sessions().require(s, Role.ADMIN);
        return x.db().read(c -> new AdminDashboard(
                x.analytics().count(c, "SELECT COUNT(*) FROM customers"), x.analytics().count(c, "SELECT COUNT(*) FROM accounts"),
                x.analytics().count(c, "SELECT COUNT(*) FROM accounts WHERE status = 'ACTIVE'"), x.analytics().count(c, "SELECT COUNT(*) FROM accounts WHERE status = 'FROZEN'"),
                x.analytics().count(c, "SELECT COUNT(*) FROM accounts WHERE status = 'PENDING'"), x.analytics().count(c, "SELECT COUNT(*) FROM transactions"),
                x.analytics().sum(c, "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE status = 'APPROVED'"), x.analytics().count(c, "SELECT COUNT(*) FROM transactions WHERE status = 'APPROVED'"),
                x.analytics().count(c, "SELECT COUNT(*) FROM transactions WHERE status = 'FAILED'"), x.analytics().count(c, "SELECT COUNT(*) FROM transactions WHERE status IN ('VERIFICATION_REQUIRED', 'PENDING_REVIEW')"),
                x.analytics().monthlyVolume(c, chartStart()), x.analytics().accountStatus(c), x.analytics().registrations(c, chartStart()), x.analytics().depositsWithdrawals(c, chartStart()),
                x.system().auditLog(c, null, Role.ADMIN.name(), null, null, null, 0, 8).rows(), x.system().auditLog(c, null, null, null, null, null, 0, 8).rows()));
    }

    public AnalystDashboard analyst(Session s) {
        x.sessions().require(s, Role.ANALYST);
        return x.db().read(c -> new AnalystDashboard(
                x.analytics().count(c, "SELECT COUNT(*) FROM transactions WHERE risk_score IS NOT NULL"), x.analytics().count(c, "SELECT COUNT(*) FROM fraud_alerts"),
                x.analytics().count(c, "SELECT COUNT(*) FROM transactions WHERE status = 'BLOCKED'"), x.analytics().count(c, "SELECT COUNT(*) FROM fraud_alerts WHERE status IN ('OPEN', 'ASSIGNED', 'UNDER_INVESTIGATION')"),
                x.analytics().count(c, "SELECT COUNT(*) FROM fraud_alerts WHERE COALESCE(outcome, status) = 'CONFIRMED_FRAUD'"), x.analytics().count(c, "SELECT COUNT(*) FROM fraud_alerts WHERE COALESCE(outcome, status) = 'FALSE_POSITIVE'"),
                x.analytics().sum(c, "SELECT ROUND(COALESCE(AVG(risk_score), 0), 1) FROM transactions WHERE risk_score IS NOT NULL"), x.analytics().count(c, "SELECT COUNT(*) FROM fraud_alerts WHERE risk_category = 'CRITICAL'"),
                // Only confirmed fraud where no money was moved. A blocked transaction alone is no proof of fraud.
                x.analytics().sum(c, "SELECT COALESCE(SUM(t.amount), 0) FROM fraud_alerts f JOIN transactions t ON t.id = f.transaction_id WHERE COALESCE(f.outcome, f.status) = 'CONFIRMED_FRAUD' AND t.status IN ('BLOCKED', 'REJECTED')"),
                x.analytics().riskDistribution(c), x.analytics().fraudTrend(c, chartStart()), x.analytics().topRules(c, 8), x.analytics().scoreBands(c), x.analytics().riskyCustomers(c, 8),
                x.fraud().alerts(c, null, AlertFilter.none(), false, 8)));
    }
}
