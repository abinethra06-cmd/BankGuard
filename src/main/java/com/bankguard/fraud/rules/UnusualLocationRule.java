package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Rule 5: the customer rarely or never pays from this simulated location. */
public final class UnusualLocationRule extends AbstractFraudRule {
    public UnusualLocationRule() { super("UNUSUAL_LOCATION"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        List<FraudContext.Past> usual = x.usual();
        if (usual.size() < MIN_HISTORY) return ok("Not enough history yet to know the usual locations.");
        // Frequency counting: how often does each location appear?
        Map<String, Long> counts = usual.stream().filter(p -> p.location() != null)
                .collect(Collectors.groupingBy(FraudContext.Past::location, Collectors.counting()));
        long share = counts.getOrDefault(x.location(), 0L) * 100 / usual.size();
        String text = "The simulated location " + x.location() + " was used in " + share + " percent of earlier transactions.";
        return share < c.threshold().longValue() ? hit(text) : ok(text);
    }
}
