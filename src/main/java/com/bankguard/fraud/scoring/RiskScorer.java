package com.bankguard.fraud.scoring;

import com.bankguard.dto.RuleResult;
import java.util.List;

/** Adds the weights of all triggered rules. The score never exceeds 100. */
public final class RiskScorer {
    public static final int MAX = 100;

    private RiskScorer() { }

    public static int score(List<RuleResult> results) {
        return Math.min(MAX, results.stream().mapToInt(RuleResult::contribution).sum());
    }
}
