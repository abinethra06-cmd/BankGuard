package com.bankguard.simulation;

import com.bankguard.config.AppConfig;
import com.bankguard.config.Database;
import com.bankguard.config.SystemSettings;
import com.bankguard.exception.ValidationException;
import com.bankguard.fraud.engine.FraudAssessment;
import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.fraud.engine.FraudEngine;
import com.bankguard.model.Role;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.SimulationRecord;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.repository.FraudRepository;
import com.bankguard.repository.SystemRepository;
import com.bankguard.security.Session;
import com.bankguard.security.SessionManager;
import com.bankguard.util.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Fraud Simulation Laboratory. It builds an invented customer history in memory and asks the same engine that checks real transactions.
 * It writes only to simulation_records. It knows no account and no balance, so it cannot move money.
 */
public final class SimulationService {
    private static final int DAYS = 60;
    private final Database db;
    private final Clock clock;
    private final SessionManager sessions;
    private final FraudEngine engine;
    private final FraudRepository fraud;
    private final SystemRepository system;

    public SimulationService(Database db, Clock clock, SessionManager sessions, FraudEngine engine, FraudRepository fraud, SystemRepository system) {
        this.db = db;
        this.clock = clock;
        this.sessions = sessions;
        this.engine = engine;
        this.fraud = fraud;
        this.system = system;
    }

    public FraudAssessment run(Session s, SimulationInput in, boolean save) {
        sessions.require(s, Role.ANALYST);
        Money.positive(in.amount());
        if (in.transactionsLast10Minutes() < 0 || in.transactionsLast10Minutes() > 50 || in.failedLogins() < 0 || in.failedLogins() > 50) throw new ValidationException("Choose numbers from 0 to 50.");
        return db.inTransaction(c -> {
            List<RuleConfig> rules = fraud.rules(c);
            SystemSettings settings = SystemSettings.of(system.settings(c));
            FraudAssessment result = engine.evaluate(context(in, LocalDate.now(clock.withZone(AppConfig.ZONE)), settings.perTransaction()), rules, settings.risk());
            if (save) {
                String hits = result.triggered().stream().map(r -> r.ruleName() + " +" + r.contribution()).collect(Collectors.joining(", "));
                fraud.addSimulation(c, s.userId(), new SimulationRecord(0, in.scenario(), in.amount(), in.summary(), result.score(), result.category(), result.decision().name(), hits.isEmpty() ? "None" : hits, clock.instant()));
            }
            return result;
        });
    }

    /** An invented customer: one payment a day of ₹1,500 to ₹2,900, mostly from Chennai, always by day. No random numbers. */
    public static FraudContext context(SimulationInput in, LocalDate day, BigDecimal limit) {
        Instant time = day.atTime(in.time()).atZone(AppConfig.ZONE).toInstant();
        List<FraudContext.Past> history = new ArrayList<>();
        for (int i = DAYS; i >= 1; i--) {
            Instant t = day.minusDays(i).atTime(10 + i % 9, 30).atZone(AppConfig.ZONE).toInstant();
            history.add(past(TransactionType.TRANSFER, new BigDecimal(1500 + i % 8 * 200), t, i % 6 == 0 ? "Bengaluru" : "Chennai", "REGULAR-" + i % 3));
        }
        if (in.recentDeposit().signum() > 0) history.add(past(TransactionType.DEPOSIT, in.recentDeposit(), time.minus(Duration.ofMinutes(45)), "Chennai", null));
        for (int i = in.amountsBelowLimit(); i >= 1; i--) history.add(past(TransactionType.TRANSFER, limit.multiply(new BigDecimal("0.96")), time.minus(Duration.ofMinutes(60L * i)), "Chennai", "REGULAR-1"));
        for (int i = in.transactionsLast10Minutes(); i >= 1; i--) history.add(past(TransactionType.TRANSFER, new BigDecimal(2000), time.minus(Duration.ofSeconds(100L * i)), "Chennai", "SIMULATED-RECEIVER"));
        history.sort(Comparator.comparing(FraudContext.Past::time));
        List<Instant> failed = new ArrayList<>();
        for (int i = 0; i < in.failedLogins(); i++) failed.add(time.minus(Duration.ofMinutes(5L + i)));
        return new FraudContext(TransactionType.TRANSFER, in.amount(), time, AppConfig.ZONE, in.device(), in.deviceKnown() ? time.minus(Duration.ofDays(200)) : null, in.location(), "SIMULATED-RECEIVER",
                in.beneficiaryAgeHours() == null ? null : time.minus(Duration.ofHours(in.beneficiaryAgeHours())), limit, history, failed, in.receiverAlerts());
    }

    private static FraudContext.Past past(TransactionType type, BigDecimal amount, Instant time, String location, String receiver) {
        return new FraudContext.Past(type, amount, time, location, receiver, TransactionStatus.APPROVED);
    }

    public List<SimulationRecord> history(Session s) {
        sessions.require(s, Role.ANALYST);
        return db.read(c -> fraud.simulations(c, s.userId(), 50));
    }

    /** Deletes only the laboratory runs of this analyst. */
    public int reset(Session s) {
        sessions.require(s, Role.ANALYST);
        return db.inTransaction(c -> fraud.clearSimulations(c, s.userId()));
    }
}
