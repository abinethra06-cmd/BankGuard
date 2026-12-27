package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Rule 7: far more transactions today than on a normal day of the last 30 days. */
public final class FrequencySpikeRule extends AbstractFraudRule {
    private static final int DAYS = 30;
    /** Four transactions a day are never a spike, even for a customer who normally makes none. */
    private static final int MIN_COUNT = 5;

    public FrequencySpikeRule() { super("FREQUENCY_SPIKE"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        Instant from = x.time().minusSeconds(c.windowMinutes() * 60L);
        List<FraudContext.Past> before = x.usual().stream().filter(p -> p.time().isBefore(from) && !p.time().isBefore(from.minus(DAYS, ChronoUnit.DAYS))).toList();
        if (before.size() < MIN_HISTORY) return ok("Not enough history yet to know a normal day.");
        int now = x.recentOutgoing(c.windowMinutes()).size() + 1;
        // Expected number of transactions in a window of this length.
        BigDecimal normal = BigDecimal.valueOf((long) before.size() * c.windowMinutes()).divide(BigDecimal.valueOf(DAYS * 1440L), 2, RoundingMode.HALF_UP);
        String text = now + " transactions within " + duration(c.windowMinutes()) + ", normal are " + plain(normal) + ".";
        boolean spike = now >= MIN_COUNT && BigDecimal.valueOf(now).compareTo(normal.multiply(c.threshold())) >= 0;
        return spike ? hit(text) : ok(text);
    }
}
