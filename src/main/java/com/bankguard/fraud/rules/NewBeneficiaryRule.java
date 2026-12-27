package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.TransactionType;
import java.time.Duration;

/** Rule 10: a high amount to a receiver who was added recently or is not saved at all. */
public final class NewBeneficiaryRule extends AbstractFraudRule {
    public NewBeneficiaryRule() { super("NEW_BENEFICIARY"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        if (x.type() != TransactionType.TRANSFER) return ok("Applies only to transfers.");
        if (x.amount().compareTo(c.threshold()) < 0) return ok("The amount is below " + rupees(c.threshold()) + ".");
        if (x.beneficiaryAdded() == null) return hit("High amount to an account that is not a saved beneficiary.");
        long minutes = Math.max(0, Duration.between(x.beneficiaryAdded(), x.time()).toMinutes());
        String age = minutes < 120 ? minutes + " minutes" : minutes < 2880 ? minutes / 60 + " hours" : minutes / 1440 + " days";
        String text = "The beneficiary was added " + age + " ago.";
        return minutes < c.windowMinutes() ? hit(text + " High amounts to new beneficiaries are risky.") : ok(text);
    }
}
