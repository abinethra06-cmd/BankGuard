package com.bankguard.controller;

import com.bankguard.model.AccountStatus;
import com.bankguard.model.TransactionType;
import java.util.List;
import java.util.function.Supplier;

/** The menu of each role. The services check the role again, so a wrong entry here would never open data. */
final class Routes {
    private Routes() { }

    static List<ShellController.Route> of(ShellController s) {
        return switch (s.session().role()) {
            case CUSTOMER -> List.of(
                    route("home", "Dashboard", "dashboard", () -> new CustomerDashboardController(s)),
                    route("accounts", "My accounts", "bank", () -> new MyAccountsController(s)),
                    route("deposit", "Deposit", "down", () -> new PaymentController(s, TransactionType.DEPOSIT)),
                    route("withdraw", "Withdraw", "up", () -> new PaymentController(s, TransactionType.WITHDRAWAL)),
                    route("transfer", "Transfer money", "transfer", () -> new PaymentController(s, TransactionType.TRANSFER)),
                    route("beneficiaries", "Beneficiaries", "people", () -> new BeneficiariesController(s)),
                    route("history", "Transactions", "list", () -> new HistoryController(s)),
                    route("statements", "Statements", "file", () -> new ReportsController(s)),
                    route("alerts", "Fraud alerts", "warning", () -> new MyAlertsController(s)),
                    route("report", "Report a transaction", "flag", () -> new ReportTransactionController(s, null)),
                    route("support", "Complaints", "chat", () -> new SupportController(s)),
                    route("notifications", "Notifications", "bell", () -> new NotificationsController(s)),
                    route("profile", "Profile and settings", "settings", () -> new ProfileController(s)));
            case ADMIN -> List.of(
                    route("home", "Dashboard", "dashboard", () -> new AdminDashboardController(s)),
                    route("customers", "Customers", "people", () -> new CustomersController(s)),
                    route("approvals", "Account approvals", "check", () -> new AccountsController(s, AccountStatus.PENDING)),
                    route("accounts", "Accounts", "bank", () -> new AccountsController(s, null)),
                    route("frozen", "Frozen accounts", "block", () -> new AccountsController(s, AccountStatus.FROZEN)),
                    route("transactions", "All transactions", "list", () -> new AllTransactionsController(s, false)),
                    route("limits", "Transaction limits", "tune", () -> new SettingsController(s, true)),
                    route("complaints", "Complaints", "chat", () -> new ComplaintsController(s)),
                    route("unlock", "Unlock requests", "lock", () -> new UnlockRequestsController(s)),
                    route("reports", "Reports", "file", () -> new ReportsController(s)),
                    route("audit", "Audit log", "history", () -> new AuditLogController(s)),
                    route("notifications", "Notifications", "bell", () -> new NotificationsController(s)),
                    route("settings", "System settings", "settings", () -> new SettingsController(s, false)),
                    route("password", "My password", "person", () -> new PasswordController(s)));
            case ANALYST -> List.of(
                    route("home", "Fraud monitoring", "dashboard", () -> new AnalystDashboardController(s)),
                    route("suspicious", "Suspicious transactions", "list", () -> new AllTransactionsController(s, true)),
                    route("queue", "Investigation queue", "warning", () -> new QueueController(s)),
                    route("case", "Investigation", "search", () -> new InvestigationController(s, null)),
                    route("risk", "Risk score analysis", "chart", () -> new RiskAnalysisController(s, null)),
                    route("rules", "Fraud rules", "tune", () -> new RulesController(s)),
                    route("lab", "Simulation lab", "lab", () -> new SimulationController(s)),
                    route("reports", "Fraud reports", "file", () -> new ReportsController(s)),
                    route("notifications", "Notifications", "bell", () -> new NotificationsController(s)),
                    route("password", "My password", "person", () -> new PasswordController(s)));
        };
    }

    private static ShellController.Route route(String key, String name, String icon, Supplier<PageController> page) { return new ShellController.Route(key, name, icon, page); }
}
