package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.TransactionType;

/** Rule 12: the receiving account already appears in several fraud alerts of any customer. */
public final class SuspiciousBeneficiaryRule extends AbstractFraudRule {
    public SuspiciousBeneficiaryRule() { super("SUSPICIOUS_BENEFICIARY"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        if (x.type() != TransactionType.TRANSFER) return ok("Applies only to transfers.");
        String text = "The receiver appears in " + x.receiverAlerts() + " fraud alerts of the last " + duration(c.windowMinutes()) + " (limit " + plain(c.threshold()) + ").";
        return x.receiverAlerts() >= c.threshold().intValue() ? hit(text) : ok(text);
    }
}
