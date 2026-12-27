package com.bankguard.config;

import com.bankguard.fraud.engine.FraudEngine;
import com.bankguard.fraud.rules.FraudRuleFactory;
import com.bankguard.notification.NotificationCenter;
import com.bankguard.security.PasswordHasher;
import com.bankguard.security.SessionManager;
import com.bankguard.service.AccountService;
import com.bankguard.service.AdminService;
import com.bankguard.service.AnalyticsService;
import com.bankguard.service.AuthService;
import com.bankguard.service.InvestigationService;
import com.bankguard.service.ReportService;
import com.bankguard.service.ServiceContext;
import com.bankguard.service.SupportService;
import com.bankguard.service.TransactionService;
import com.bankguard.simulation.SimulationService;
import java.time.Clock;

/** Builds all services once and connects them through their constructors. There is no framework and no global state. */
public final class AppContext implements AutoCloseable {
    private final Database database;
    private final NotificationCenter center;
    private final ServiceContext shared;
    private final AuthService auth;
    private final AccountService accounts;
    private final TransactionService transactions;
    private final InvestigationService investigations;
    private final SupportService support;
    private final AdminService admin;
    private final AnalyticsService analytics;
    private final SimulationService simulation;
    private final ReportService reports;

    public AppContext(Database database, Clock clock, PasswordHasher hasher) {
        this.database = database;
        center = new NotificationCenter();
        shared = ServiceContext.create(database, clock, hasher, center);
        FraudEngine engine = new FraudEngine(FraudRuleFactory.createAll());
        accounts = new AccountService(shared);
        auth = new AuthService(shared, accounts);
        transactions = new TransactionService(shared, auth, engine);
        investigations = new InvestigationService(shared);
        support = new SupportService(shared, accounts);
        admin = new AdminService(shared);
        analytics = new AnalyticsService(shared);
        simulation = new SimulationService(database, clock, shared.sessions(), engine, shared.fraud(), shared.system());
        reports = new ReportService(shared, investigations, analytics);
    }

    public Database database() { return database; }
    public NotificationCenter center() { return center; }
    public SessionManager sessions() { return shared.sessions(); }
    public AuthService auth() { return auth; }
    public AccountService accounts() { return accounts; }
    public TransactionService transactions() { return transactions; }
    public InvestigationService investigations() { return investigations; }
    public SupportService support() { return support; }
    public AdminService admin() { return admin; }
    public AnalyticsService analytics() { return analytics; }
    public SimulationService simulation() { return simulation; }
    public ReportService reports() { return reports; }

    @Override public void close() {
        center.close();
        database.close();
    }
}
