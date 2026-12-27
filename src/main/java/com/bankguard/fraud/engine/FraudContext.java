package com.bankguard.fraud.engine;

import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

/**
 * Everything the rules may look at. The live system fills it from MySQL, the laboratory from the form.
 * The rules have no database access, which makes them safe to simulate and easy to test.
 *
 * @param deviceFirstSeen   null if this simulated device was never used before
 * @param beneficiaryAdded  null if the receiver is not a saved beneficiary
 * @param history           earlier transactions of this customer, oldest first
 */
public record FraudContext(TransactionType type, BigDecimal amount, Instant time, ZoneId zone,
                           String device, Instant deviceFirstSeen, String location,
                           String receiver, Instant beneficiaryAdded, BigDecimal transactionLimit,
                           List<Past> history, List<Instant> failedLogins, int receiverAlerts) {

    /** One earlier transaction. */
    public record Past(TransactionType type, BigDecimal amount, Instant time, String location, String receiver, TransactionStatus status) {
        public boolean outgoing() { return type != TransactionType.DEPOSIT; }
        public boolean completed() { return status == TransactionStatus.APPROVED; }
    }

    /** Completed withdrawals and transfers: the normal behaviour of the customer. */
    public List<Past> usual() { return history.stream().filter(p -> p.outgoing() && p.completed()).toList(); }

    /** All attempts to move money out within the last minutes. The current transaction is not included. */
    public List<Past> recentOutgoing(int minutes) {
        Instant from = time.minusSeconds(minutes * 60L);
        return history.stream().filter(p -> p.outgoing() && !p.time().isBefore(from) && !p.time().isAfter(time)).toList();
    }
}
