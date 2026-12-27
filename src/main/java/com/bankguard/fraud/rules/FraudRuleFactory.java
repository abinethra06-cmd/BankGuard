package com.bankguard.fraud.rules;

import java.util.List;

/** Factory pattern: the only place that knows all rule classes. A new rule is added here and in the table fraud_rules. */
public final class FraudRuleFactory {
    private FraudRuleFactory() { }

    public static List<FraudRule> createAll() {
        return List.of(new LargeAmountRule(), new RapidTransactionsRule(), new FailedLoginsRule(), new NewDeviceRule(),
                new UnusualLocationRule(), new MultipleBeneficiariesRule(), new FrequencySpikeRule(), new UnusualTimeRule(),
                new LimitEvasionRule(), new NewBeneficiaryRule(), new RapidMovementRule(), new SuspiciousBeneficiaryRule());
    }
}
