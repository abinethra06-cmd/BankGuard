package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Rule 9: repeated amounts just below the transaction limit. */
public final class LimitEvasionRule extends AbstractFraudRule {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public LimitEvasionRule() { super("LIMIT_EVASION"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        BigDecimal from = x.transactionLimit().multiply(c.threshold()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        if (x.amount().compareTo(from) < 0) return ok("The amount is not close to the limit of " + rupees(x.transactionLimit()) + ".");
        long earlier = x.recentOutgoing(c.windowMinutes()).stream().filter(p -> p.amount().compareTo(from) >= 0).count();
        String text = (earlier + 1) + " amounts between " + rupees(from) + " and the limit of " + rupees(x.transactionLimit()) + " within " + duration(c.windowMinutes()) + ".";
        return earlier >= 1 ? hit(text) : ok(text);
    }
}
