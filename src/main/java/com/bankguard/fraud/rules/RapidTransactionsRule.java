package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

/** Rule 2: many attempts to move money within a short sliding window. */
public final class RapidTransactionsRule extends AbstractFraudRule {
    public RapidTransactionsRule() { super("RAPID_TRANSACTIONS"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        int limit = c.threshold().intValue();
        int most = busiestWindow(x, Duration.ofMinutes(c.windowMinutes()));
        String text = most + " transactions within " + duration(c.windowMinutes()) + " (limit " + limit + ").";
        return most >= limit ? hit(text) : ok(text);
    }

    /**
     * Sliding window over the recent times, ending with the current transaction. Old times leave at the front
     * of the queue, new ones enter at the back. Each time enters and leaves once, so the cost is O(n).
     */
    static int busiestWindow(FraudContext x, Duration window) {
        Deque<Instant> inside = new ArrayDeque<>();
        for (FraudContext.Past p : x.history()) {
            if (p.outgoing() && !p.time().isAfter(x.time())) push(inside, p.time(), window);
        }
        push(inside, x.time(), window);
        return inside.size();
    }

    private static void push(Deque<Instant> inside, Instant next, Duration window) {
        while (!inside.isEmpty() && inside.peekFirst().isBefore(next.minus(window))) inside.pollFirst();
        inside.addLast(next);
    }
}
