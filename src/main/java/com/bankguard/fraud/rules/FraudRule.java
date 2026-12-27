package com.bankguard.fraud.rules;

import com.bankguard.dto.RuleResult;
import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;

/** Strategy pattern: each rule is one interchangeable check with the same method. */
public interface FraudRule {
    /** Matches the id in the table fraud_rules. */
    String id();

    RuleResult evaluate(FraudContext context, RuleConfig config);
}
