package com.bankguard.service;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.model.AccountStatus;
import com.bankguard.model.AlertStatus;
import com.bankguard.model.FraudAlert;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** State changes of transactions, alerts and accounts, and the order of the investigation queue. */
class WorkflowTest {
    @ParameterizedTest @EnumSource(value = TransactionStatus.class, names = {"APPROVED", "BLOCKED", "REJECTED", "FAILED", "CANCELLED"})
    void finalTransactionStatesNeverChange(TransactionStatus state) { for (TransactionStatus next : TransactionStatus.values()) assertFalse(state.canBecome(next)); }

    @Test void waitingTransactionsCanEndInFourWays() {
        for (TransactionStatus state : List.of(TransactionStatus.VERIFICATION_REQUIRED, TransactionStatus.PENDING_REVIEW)) {
            assertTrue(state.canBecome(TransactionStatus.APPROVED));
            assertTrue(state.canBecome(TransactionStatus.REJECTED));
            assertTrue(state.canBecome(TransactionStatus.FAILED));
            assertTrue(state.canBecome(TransactionStatus.CANCELLED));
            assertFalse(state.canBecome(TransactionStatus.BLOCKED));
        }
    }

    @Test void investigationFollowsTheFixedOrder() {
        assertTrue(AlertStatus.OPEN.canBecome(AlertStatus.ASSIGNED));
        assertTrue(AlertStatus.ASSIGNED.canBecome(AlertStatus.UNDER_INVESTIGATION));
        assertTrue(AlertStatus.UNDER_INVESTIGATION.canBecome(AlertStatus.CONFIRMED_FRAUD));
        assertTrue(AlertStatus.UNDER_INVESTIGATION.canBecome(AlertStatus.FALSE_POSITIVE));
        assertTrue(AlertStatus.FALSE_POSITIVE.canBecome(AlertStatus.RESOLVED));
        assertFalse(AlertStatus.OPEN.canBecome(AlertStatus.CONFIRMED_FRAUD));
        assertFalse(AlertStatus.CONFIRMED_FRAUD.canBecome(AlertStatus.FALSE_POSITIVE));
        assertFalse(AlertStatus.RESOLVED.canBecome(AlertStatus.OPEN));
    }

    @Test void rejectedAccountsStayRejected() {
        assertTrue(AccountStatus.FROZEN.canBecome(AccountStatus.ACTIVE));
        assertFalse(AccountStatus.PENDING.canBecome(AccountStatus.FROZEN));
        for (AccountStatus next : AccountStatus.values()) assertFalse(AccountStatus.REJECTED.canBecome(next));
    }

    private static FraudAlert alert(long id, int score, int minute, AlertStatus status) {
        return new FraudAlert(id, id, "BG-" + id, "ENGINE", TransactionType.TRANSFER, BigDecimal.TEN, 1, "A", "C", score, RiskCategory.HIGH, status, null, null, null, TransactionStatus.BLOCKED, Instant.ofEpochSecond(minute * 60L), null);
    }

    @Test void theQueueStartsWithTheHighestScoreThenTheOldest() {
        InvestigationQueue q = new InvestigationQueue(List.of(alert(1, 70, 5, AlertStatus.OPEN), alert(2, 95, 9, AlertStatus.ASSIGNED), alert(3, 95, 3, AlertStatus.OPEN), alert(4, 100, 1, AlertStatus.RESOLVED)));
        assertEquals(3, q.next().orElseThrow().id());
        assertEquals(List.of(2L, 1L), q.drain().stream().map(FraudAlert::id).toList());
        assertTrue(q.next().isEmpty());
    }
}
