package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Rule 1: the amount is at least N times the customer's own average. */
public final class LargeAmountRule extends AbstractFraudRule {
    public LargeAmountRule() { super("LARGE_AMOUNT"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        List<FraudContext.Past> usual = x.usual();
        if (usual.size() < MIN_HISTORY) return ok("Not enough history yet to know a normal amount.");
        BigDecimal sum = usual.stream().map(FraudContext.Past::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal average = sum.divide(BigDecimal.valueOf(usual.size()), 2, RoundingMode.HALF_UP);
        BigDecimal times = x.amount().divide(average, 1, RoundingMode.HALF_UP);
        String text = rupees(x.amount()) + " is " + plain(times) + " times the customer's average of " + rupees(average) + ".";
        return x.amount().compareTo(average.multiply(c.threshold())) >= 0 ? hit(text) : ok(text);
    }
}
