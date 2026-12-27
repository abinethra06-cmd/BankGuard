package com.bankguard.fraud.rules;

import com.bankguard.dto.RuleResult;
import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import com.bankguard.util.Money;
import java.math.BigDecimal;

/** Shared parts of all rules: the switched-off case and the building of results. Subclasses add only their check. */
public abstract class AbstractFraudRule implements FraudRule {
    /** With fewer completed transactions there is no "normal" to compare with. */
    protected static final int MIN_HISTORY = 5;
    private final String id;

    protected AbstractFraudRule(String id) { this.id = id; }

    @Override public final String id() { return id; }

    @Override public final RuleResult evaluate(FraudContext context, RuleConfig config) {
        if (!config.enabled()) return new RuleResult(id, config.name(), false, 0, "This rule is switched off.");
        Finding f = check(context, config);
        return new RuleResult(id, config.name(), f.triggered(), f.triggered() ? config.weight() : 0, f.explanation());
    }

    protected record Finding(boolean triggered, String explanation) { }

    protected abstract Finding check(FraudContext x, RuleConfig config);

    protected static Finding hit(String explanation) { return new Finding(true, explanation); }
    protected static Finding ok(String explanation) { return new Finding(false, explanation); }
    protected static String rupees(BigDecimal amount) { return Money.format(amount); }

    protected static String plain(BigDecimal number) { return number.stripTrailingZeros().toPlainString(); }

    protected static String duration(int minutes) {
        if (minutes >= 2880 && minutes % 1440 == 0) return minutes / 1440 + " days";
        return minutes >= 120 && minutes % 60 == 0 ? minutes / 60 + " hours" : minutes + " minutes";
    }
}
