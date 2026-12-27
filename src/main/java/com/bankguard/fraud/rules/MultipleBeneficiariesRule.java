package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.TransactionType;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Rule 6: transfers to several different accounts in a short time. */
public final class MultipleBeneficiariesRule extends AbstractFraudRule {
    public MultipleBeneficiariesRule() { super("MULTIPLE_BENEFICIARIES"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        if (x.type() != TransactionType.TRANSFER) return ok("Applies only to transfers.");
        Set<String> receivers = new HashSet<>();   // A set keeps each account only once.
        x.recentOutgoing(c.windowMinutes()).stream().map(FraudContext.Past::receiver).filter(Objects::nonNull).forEach(receivers::add);
        receivers.add(x.receiver());
        String text = receivers.size() + " different receivers within " + duration(c.windowMinutes()) + " (limit " + plain(c.threshold()) + ").";
        return receivers.size() >= c.threshold().intValue() ? hit(text) : ok(text);
    }
}
