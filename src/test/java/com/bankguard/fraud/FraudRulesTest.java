package com.bankguard.fraud;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.dto.RuleResult;
import com.bankguard.fraud.rules.FailedLoginsRule;
import com.bankguard.fraud.rules.FraudRule;
import com.bankguard.fraud.rules.FraudRuleFactory;
import com.bankguard.fraud.rules.FrequencySpikeRule;
import com.bankguard.fraud.rules.LargeAmountRule;
import com.bankguard.fraud.rules.LimitEvasionRule;
import com.bankguard.fraud.rules.MultipleBeneficiariesRule;
import com.bankguard.fraud.rules.NewBeneficiaryRule;
import com.bankguard.fraud.rules.NewDeviceRule;
import com.bankguard.fraud.rules.RapidMovementRule;
import com.bankguard.fraud.rules.RapidTransactionsRule;
import com.bankguard.fraud.rules.SuspiciousBeneficiaryRule;
import com.bankguard.fraud.rules.UnusualLocationRule;
import com.bankguard.fraud.rules.UnusualTimeRule;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.TransactionType;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Each of the twelve rules: one case just inside the limit and one just outside. */
class FraudRulesTest {
    private static final Duration MINUTE = Duration.ofMinutes(1);

    @Test void rule01LargeAmount() {
        RuleFixture f = RuleFixture.calm();
        f.amount = "2999.99";
        assertFalse(f.hits(new LargeAmountRule()));
        f.amount = "3000";
        RuleResult r = f.run(new LargeAmountRule());
        assertTrue(r.triggered());
        assertEquals(30, r.contribution());
        assertTrue(r.explanation().contains("₹1,000.00"));
    }

    @Test void rule01NeedsSomeHistory() {
        RuleFixture f = new RuleFixture().past("10", MINUTE, "R1");
        f.amount = "90000";
        assertFalse(f.hits(new LargeAmountRule()));
    }

    @Test void rule02RapidTransactions() {
        RuleFixture f = RuleFixture.calm().past("100", MINUTE.multipliedBy(9), "R1").past("100", MINUTE.multipliedBy(5), "R1");
        assertFalse(f.hits(new RapidTransactionsRule()));
        f.past("100", MINUTE.multipliedBy(10), "R1");   // exactly at the border of the window
        assertTrue(f.hits(new RapidTransactionsRule()));
    }

    @Test void rule02IgnoresOlderTransactionsAndDeposits() {
        RuleFixture f = RuleFixture.calm().past("100", MINUTE.multipliedBy(11), "R1").past("100", MINUTE.multipliedBy(12), "R1").past("100", MINUTE, "R1").past(TransactionType.DEPOSIT, "100", MINUTE, null, "Chennai");
        assertFalse(f.hits(new RapidTransactionsRule()));
    }

    @Test void rule03FailedLogins() {
        RuleFixture f = RuleFixture.calm();
        f.failedLogins.addAll(List.of(f.now.minus(MINUTE), f.now.minus(MINUTE.multipliedBy(2)), f.now.minus(MINUTE.multipliedBy(121))));
        assertFalse(f.hits(new FailedLoginsRule()));
        f.failedLogins.add(f.now.minus(MINUTE.multipliedBy(120)));
        assertTrue(f.hits(new FailedLoginsRule()));
    }

    @Test void rule04NewDevice() {
        RuleFixture f = RuleFixture.calm();
        f.deviceFirstSeen = f.now.minus(Duration.ofHours(24));
        assertFalse(f.hits(new NewDeviceRule()));
        f.deviceFirstSeen = f.now.minus(Duration.ofHours(23));
        assertTrue(f.hits(new NewDeviceRule()));
        f.deviceFirstSeen = null;
        assertTrue(f.hits(new NewDeviceRule()));
    }

    @Test void rule05UnusualLocation() {
        RuleFixture f = RuleFixture.calm();
        assertFalse(f.hits(new UnusualLocationRule()));
        f.location = "Dubai";
        assertTrue(f.hits(new UnusualLocationRule()));
        for (int i = 0; i < 3; i++) f.past(TransactionType.TRANSFER, "1000", Duration.ofDays(30 + i), "R1", "Dubai");   // now 3 of 23, about 13 percent
        assertFalse(f.hits(new UnusualLocationRule()));
    }

    @Test void rule06MultipleBeneficiaries() {
        RuleFixture f = RuleFixture.calm().past("100", MINUTE.multipliedBy(30), "R2").past("100", MINUTE.multipliedBy(20), "R2");
        assertFalse(f.hits(new MultipleBeneficiariesRule()));   // R1 and R2 are only two receivers
        f.past("100", MINUTE.multipliedBy(60), "R3");
        assertTrue(f.hits(new MultipleBeneficiariesRule()));
        f.type = TransactionType.WITHDRAWAL;
        assertFalse(f.hits(new MultipleBeneficiariesRule()));
    }

    @Test void rule07FrequencySpike() {
        RuleFixture f = RuleFixture.calm();
        for (int i = 1; i <= 3; i++) f.past("100", Duration.ofHours(i * 2), "R1");
        assertFalse(f.hits(new FrequencySpikeRule()));   // four today
        f.past("100", Duration.ofHours(8), "R1");
        assertTrue(f.hits(new FrequencySpikeRule()));    // five today, normal is less than one
    }

    @Test void rule08UnusualTime() {
        RuleFixture f = RuleFixture.calm();
        f.time = LocalDateTime.parse("2026-06-15T04:59").atZone(RuleFixture.ZONE).toInstant();
        assertTrue(f.hits(new UnusualTimeRule()));
        f.time = LocalDateTime.parse("2026-06-15T05:00").atZone(RuleFixture.ZONE).toInstant();
        assertFalse(f.hits(new UnusualTimeRule()));
    }

    @Test void rule08AcceptsNightWorkers() {
        RuleFixture f = new RuleFixture();
        for (int i = 1; i <= 10; i++) f.past("1000", Duration.ofDays(i).plusHours(12), "R1");   // always at 02:00
        f.time = LocalDateTime.parse("2026-06-15T03:00").atZone(RuleFixture.ZONE).toInstant();
        assertFalse(f.hits(new UnusualTimeRule()));
    }

    @Test void rule09LimitEvasion() {
        RuleFixture f = RuleFixture.calm();
        f.amount = "95000";
        assertFalse(f.hits(new LimitEvasionRule()));   // one amount near the limit is fine
        f.past("90000", Duration.ofHours(3), "R1");
        assertTrue(f.hits(new LimitEvasionRule()));
        f.amount = "89999.99";
        assertFalse(f.hits(new LimitEvasionRule()));
    }

    @Test void rule10NewBeneficiary() {
        RuleFixture f = RuleFixture.calm();
        f.amount = "25000";
        f.beneficiaryAdded = f.now.minus(Duration.ofHours(24));
        assertFalse(f.hits(new NewBeneficiaryRule()));
        f.beneficiaryAdded = f.now.minus(Duration.ofHours(23));
        assertTrue(f.hits(new NewBeneficiaryRule()));
        f.beneficiaryAdded = null;
        assertTrue(f.hits(new NewBeneficiaryRule()));
        f.amount = "24999.99";
        assertFalse(f.hits(new NewBeneficiaryRule()));
    }

    @Test void rule11RapidMovement() {
        RuleFixture f = RuleFixture.calm().past(TransactionType.DEPOSIT, "50000", MINUTE.multipliedBy(60), null, "Chennai");
        f.amount = "34000";
        assertFalse(f.hits(new RapidMovementRule()));
        f.past("1000", MINUTE.multipliedBy(30), "R1");   // 1,000 plus 34,000 are 70 percent
        assertTrue(f.hits(new RapidMovementRule()));
    }

    @Test void rule11IgnoresSmallAndOldDeposits() {
        RuleFixture f = RuleFixture.calm().past(TransactionType.DEPOSIT, "9999", MINUTE, null, "Chennai").past(TransactionType.DEPOSIT, "50000", MINUTE.multipliedBy(121), null, "Chennai");
        f.amount = "50000";
        assertFalse(f.hits(new RapidMovementRule()));
    }

    @Test void rule12SuspiciousBeneficiary() {
        RuleFixture f = RuleFixture.calm();
        f.receiverAlerts = 1;
        assertFalse(f.hits(new SuspiciousBeneficiaryRule()));
        f.receiverAlerts = 2;
        assertTrue(f.hits(new SuspiciousBeneficiaryRule()));
    }

    @Test void switchedOffRulesNeverCount() {
        RuleFixture f = RuleFixture.calm();
        f.deviceFirstSeen = null;
        RuleResult r = new NewDeviceRule().evaluate(f.build(), new RuleConfig("NEW_DEVICE", "New device", "", "", 20, new BigDecimal(24), 0, false));
        assertFalse(r.triggered());
        assertEquals(0, r.contribution());
    }

    @Test void theFactoryCreatesTwelveDifferentRules() {
        assertEquals(12, FraudRuleFactory.createAll().stream().map(FraudRule::id).distinct().count());
        assertEquals(RuleFixture.defaults().stream().map(RuleConfig::id).collect(Collectors.toSet()), FraudRuleFactory.createAll().stream().map(FraudRule::id).collect(Collectors.toSet()));
    }
}
