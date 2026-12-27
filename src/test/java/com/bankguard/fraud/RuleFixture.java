package com.bankguard.fraud;

import com.bankguard.config.AppConfig;
import com.bankguard.dto.RuleResult;
import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.fraud.rules.FraudRule;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Builds a customer with a calm history. Each test changes only the part that it checks. */
final class RuleFixture {
    static final ZoneId ZONE = AppConfig.ZONE;
    final Instant now = LocalDateTime.parse("2026-06-15T14:00").atZone(ZONE).toInstant();
    final List<FraudContext.Past> history = new ArrayList<>();
    final List<Instant> failedLogins = new ArrayList<>();
    TransactionType type = TransactionType.TRANSFER;
    String amount = "1000";
    Instant time = now;
    Instant deviceFirstSeen = now.minus(Duration.ofDays(100));
    String location = "Chennai";
    String receiver = "R1";
    Instant beneficiaryAdded = now.minus(Duration.ofDays(100));
    int receiverAlerts;

    /** Twenty transfers of ₹1,000, one each day at noon from Chennai. */
    static RuleFixture calm() {
        RuleFixture f = new RuleFixture();
        for (int i = 20; i >= 1; i--) f.past("1000", Duration.ofDays(i).plusHours(2), "R1");
        return f;
    }

    RuleFixture past(String amount, Duration ago, String receiver) { return past(TransactionType.TRANSFER, amount, ago, receiver, "Chennai"); }

    RuleFixture past(TransactionType type, String amount, Duration ago, String receiver, String location) {
        history.add(new FraudContext.Past(type, new BigDecimal(amount), now.minus(ago), location, receiver, TransactionStatus.APPROVED));
        history.sort(Comparator.comparing(FraudContext.Past::time));
        return this;
    }

    FraudContext build() {
        return new FraudContext(type, new BigDecimal(amount), time, ZONE, "Laptop", deviceFirstSeen, location, receiver, beneficiaryAdded, new BigDecimal(100000), history, failedLogins, receiverAlerts);
    }

    static RuleConfig config(String id, int weight, String threshold, int window) { return new RuleConfig(id, id, "", "", weight, new BigDecimal(threshold), window, true); }

    /** Same values as in schema.sql. */
    static List<RuleConfig> defaults() {
        return List.of(config("LARGE_AMOUNT", 30, "3", 0), config("RAPID_TRANSACTIONS", 25, "4", 10), config("FAILED_LOGINS", 20, "3", 120), config("NEW_DEVICE", 20, "24", 0), config("UNUSUAL_LOCATION", 20, "10", 0),
                config("MULTIPLE_BENEFICIARIES", 20, "3", 60), config("FREQUENCY_SPIKE", 15, "3", 1440), config("UNUSUAL_TIME", 10, "5", 0), config("LIMIT_EVASION", 25, "90", 1440), config("NEW_BENEFICIARY", 20, "25000", 1440),
                config("RAPID_MOVEMENT", 25, "70", 120), config("SUSPICIOUS_BENEFICIARY", 30, "2", 129600));
    }

    RuleResult run(FraudRule rule) {
        RuleConfig c = defaults().stream().filter(d -> d.id().equals(rule.id())).findFirst().orElseThrow();
        return rule.evaluate(build(), c);
    }

    boolean hits(FraudRule rule) { return run(rule).triggered(); }
}
