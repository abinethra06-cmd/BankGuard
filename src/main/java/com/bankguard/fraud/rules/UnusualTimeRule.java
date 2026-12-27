package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.time.ZonedDateTime;

/** Rule 8: a transaction at night by a customer who is normally not active at night. */
public final class UnusualTimeRule extends AbstractFraudRule {
    private static final int USUAL_SHARE = 10;

    public UnusualTimeRule() { super("UNUSUAL_TIME"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        int end = c.threshold().intValue();
        ZonedDateTime local = x.time().atZone(x.zone());
        String at = String.format("%02d:%02d", local.getHour(), local.getMinute());
        if (local.getHour() >= end) return ok("The time " + at + " is outside the night hours (00:00 to " + String.format("%02d:00", end) + ").");
        long night = x.usual().stream().filter(p -> p.time().atZone(x.zone()).getHour() < end).count();
        long share = x.usual().isEmpty() ? 0 : night * 100 / x.usual().size();
        String text = "The time " + at + " is at night. Only " + share + " percent of earlier transactions were at night.";
        return share < USUAL_SHARE ? hit(text) : ok("The time " + at + " is at night, but this is normal for the customer (" + share + " percent).");
    }
}
