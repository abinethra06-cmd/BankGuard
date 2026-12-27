package com.bankguard.fraud.engine;

import com.bankguard.dto.RuleResult;
import com.bankguard.fraud.rules.FraudRule;
import com.bankguard.fraud.scoring.RiskScorer;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.RuleConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Runs all rules and builds the decision. It is a pure calculation: the same input always gives the same result.
 * It uses fixed rules, not machine learning, and it never touches a balance.
 */
public final class FraudEngine {
    private final Map<String, FraudRule> rules = new LinkedHashMap<>();

    public FraudEngine(List<FraudRule> rules) { rules.forEach(r -> this.rules.put(r.id(), r)); }

    public FraudAssessment evaluate(FraudContext context, List<RuleConfig> configs, RiskThresholds thresholds) {
        List<RuleResult> results = new ArrayList<>();
        for (RuleConfig config : configs) {
            FraudRule rule = rules.get(config.id());   // HashMap lookup, O(1)
            if (rule != null) results.add(rule.evaluate(context, config));
        }
        int score = RiskScorer.score(results);
        RiskCategory category = thresholds.category(score);
        return new FraudAssessment(score, category, RiskThresholds.decision(category), RiskThresholds.action(category), explain(results), List.copyOf(results));
    }

    private static String explain(List<RuleResult> results) {
        List<RuleResult> hits = results.stream().filter(RuleResult::triggered)
                .sorted(Comparator.comparingInt(RuleResult::contribution).reversed()).toList();
        if (hits.isEmpty()) return "No rule was triggered. The transaction fits the customer's normal behaviour.";
        return hits.stream().map(RuleResult::explanation).collect(Collectors.joining(" "));
    }
}
