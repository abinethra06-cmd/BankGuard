package com.bankguard.fraud;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.dto.RuleResult;
import com.bankguard.exception.ValidationException;
import com.bankguard.fraud.engine.FraudAssessment;
import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.fraud.engine.FraudEngine;
import com.bankguard.fraud.rules.FraudRuleFactory;
import com.bankguard.fraud.scoring.RiskScorer;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.TransactionStatus;
import com.bankguard.simulation.Scenario;
import com.bankguard.simulation.SimulationService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FraudEngineTest {
    private final FraudEngine engine = new FraudEngine(FraudRuleFactory.createAll());

    @ParameterizedTest @CsvSource({"0,LOW,APPROVED", "29,LOW,APPROVED", "30,MEDIUM,VERIFICATION_REQUIRED", "59,MEDIUM,VERIFICATION_REQUIRED", "60,HIGH,PENDING_REVIEW", "79,HIGH,PENDING_REVIEW", "80,CRITICAL,BLOCKED", "100,CRITICAL,BLOCKED"})
    void bordersOfTheCategories(int score, RiskCategory category, TransactionStatus decision) {
        assertEquals(category, RiskThresholds.DEFAULT.category(score));
        assertEquals(decision, RiskThresholds.decision(category));
    }

    @Test void bordersMustRise() {
        assertThrows(ValidationException.class, () -> new RiskThresholds(60, 60, 80));
        assertThrows(ValidationException.class, () -> new RiskThresholds(30, 60, 101));
    }

    @Test void theScoreIsTheSumAndNeverAbove100() {
        assertEquals(45, RiskScorer.score(List.of(new RuleResult("A", "A", true, 20, ""), new RuleResult("B", "B", true, 25, ""), new RuleResult("C", "C", false, 0, ""))));
        assertEquals(100, RiskScorer.score(List.of(new RuleResult("A", "A", true, 80, ""), new RuleResult("B", "B", true, 80, ""))));
        assertEquals(0, RiskScorer.score(List.of()));
    }

    @Test void normalPaymentIsApproved() {
        FraudAssessment a = engine.evaluate(RuleFixture.calm().build(), RuleFixture.defaults(), RiskThresholds.DEFAULT);
        assertEquals(0, a.score());
        assertEquals(TransactionStatus.APPROVED, a.decision());
        assertEquals(12, a.results().size());
    }

    /** The example of the project description: 30 + 20 + 25 + 10 = 85. */
    @Test void exampleWithFourRulesIsBlocked() {
        RuleFixture f = new RuleFixture();
        f.time = LocalDateTime.parse("2026-06-15T02:00").atZone(RuleFixture.ZONE).toInstant();
        for (int i = 2; i <= 60; i++) f.past("5000", Duration.ofDays(i), "R1");
        for (int i = 1; i <= 3; i++) f.past("5000", Duration.ofHours(12).plusMinutes(2L * i), "R1");
        f.amount = "85000";
        f.beneficiaryAdded = f.time.minus(Duration.ofHours(1));
        FraudAssessment a = engine.evaluate(f.build(), RuleFixture.defaults(), RiskThresholds.DEFAULT);
        assertEquals(List.of("LARGE_AMOUNT", "RAPID_TRANSACTIONS", "UNUSUAL_TIME", "NEW_BENEFICIARY"), a.triggered().stream().map(RuleResult::ruleId).toList());
        assertEquals(85, a.score());
        assertEquals(TransactionStatus.BLOCKED, a.decision());
        assertTrue(a.explanation().startsWith("₹85,000.00 is"));
    }

    @Test void sameInputGivesTheSameResult() {
        FraudContext x = SimulationService.context(Scenario.COMBINED.input(), LocalDate.of(2026, 6, 15), new BigDecimal(100000));
        assertEquals(engine.evaluate(x, RuleFixture.defaults(), RiskThresholds.DEFAULT), engine.evaluate(x, RuleFixture.defaults(), RiskThresholds.DEFAULT));
    }

    @ParameterizedTest @CsvSource({"NORMAL,LOW,", "LARGE,MEDIUM,LARGE_AMOUNT", "RAPID,MEDIUM,RAPID_TRANSACTIONS", "LOCATION,LOW,UNUSUAL_LOCATION", "DEVICE,LOW,NEW_DEVICE", "FAILED_LOGINS,LOW,FAILED_LOGINS", "NEW_BENEFICIARY,MEDIUM,NEW_BENEFICIARY", "LIMIT_EVASION,MEDIUM,LIMIT_EVASION", "RAPID_MOVEMENT,MEDIUM,RAPID_MOVEMENT", "COMBINED,CRITICAL,SUSPICIOUS_BENEFICIARY"})
    void laboratoryScenariosTriggerTheirRule(Scenario scenario, RiskCategory category, String rule) {
        FraudAssessment a = engine.evaluate(SimulationService.context(scenario.input(), LocalDate.of(2026, 6, 15), new BigDecimal(100000)), RuleFixture.defaults(), RiskThresholds.DEFAULT);
        assertEquals(category, a.category(), a.score() + " " + a.triggered());
        if (rule == null) assertTrue(a.triggered().isEmpty());
        else assertTrue(a.triggered().stream().anyMatch(r -> r.ruleId().equals(rule)), a.triggered().toString());
    }
}
