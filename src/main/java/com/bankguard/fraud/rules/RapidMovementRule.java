package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;

/** Rule 11: a large deposit is moved out again almost at once. */
public final class RapidMovementRule extends AbstractFraudRule {
    /** Smaller deposits are normal everyday money. */
    private static final BigDecimal LARGE = new BigDecimal("10000.00");

    public RapidMovementRule() { super("RAPID_MOVEMENT"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        Instant from = x.time().minusSeconds(c.windowMinutes() * 60L);
        Optional<FraudContext.Past> deposit = x.history().stream()
                .filter(p -> !p.outgoing() && p.completed() && !p.time().isBefore(from) && !p.time().isAfter(x.time()) && p.amount().compareTo(LARGE) >= 0)
                .max(Comparator.comparing(FraudContext.Past::amount));
        if (deposit.isEmpty()) return ok("No deposit of " + rupees(LARGE) + " or more in the last " + duration(c.windowMinutes()) + ".");
        FraudContext.Past d = deposit.get();
        BigDecimal out = x.history().stream().filter(p -> p.outgoing() && p.completed() && p.time().isAfter(d.time()))
                .map(FraudContext.Past::amount).reduce(x.amount(), BigDecimal::add);
        BigDecimal percent = out.multiply(BigDecimal.valueOf(100)).divide(d.amount(), 0, RoundingMode.HALF_UP);
        String text = plain(percent) + " percent of the deposit of " + rupees(d.amount()) + " would leave the account within " + duration(c.windowMinutes()) + ".";
        return percent.compareTo(c.threshold()) >= 0 ? hit(text) : ok(text);
    }
}
