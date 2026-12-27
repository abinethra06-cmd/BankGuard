package com.bankguard.fraud.engine;

import com.bankguard.dto.RuleResult;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.TransactionStatus;
import java.util.List;

/** The complete, explainable result for one transaction. */
public record FraudAssessment(int score, RiskCategory category, TransactionStatus decision, String recommendedAction,
                              String explanation, List<RuleResult> results) {
    public List<RuleResult> triggered() { return results.stream().filter(RuleResult::triggered).toList(); }
}
