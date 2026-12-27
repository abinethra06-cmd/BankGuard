package com.bankguard.service;

import com.bankguard.config.Database;
import com.bankguard.config.SystemSettings;
import com.bankguard.notification.NotificationCenter;
import com.bankguard.repository.AccountRepository;
import com.bankguard.repository.AnalyticsRepository;
import com.bankguard.repository.FraudRepository;
import com.bankguard.repository.SystemRepository;
import com.bankguard.repository.TransactionRepository;
import com.bankguard.repository.UserRepository;
import com.bankguard.security.PasswordHasher;
import com.bankguard.security.SessionManager;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Shared tools of all services. They come in through the constructor (dependency injection), so tests can replace the clock or database. */
public record ServiceContext(Database db, Clock clock, SessionManager sessions, PasswordHasher hasher, NotificationCenter center,
                             UserRepository users, AccountRepository accounts, TransactionRepository transactions,
                             FraudRepository fraud, SystemRepository system, AnalyticsRepository analytics) {

    public static ServiceContext create(Database db, Clock clock, PasswordHasher hasher, NotificationCenter center) {
        return new ServiceContext(db, clock, new SessionManager(clock), hasher, center, new UserRepository(), new AccountRepository(),
                new TransactionRepository(), new FraudRepository(), new SystemRepository(), new AnalyticsRepository());
    }

    /** MySQL stores microseconds, so the clock is cut to the same precision. */
    Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }

    SystemSettings settings(Connection c) throws SQLException { return SystemSettings.of(system.settings(c)); }
}
