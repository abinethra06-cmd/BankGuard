package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.time.Duration;

/** Rule 4: the simulated device was never used before, or only since a few hours. */
public final class NewDeviceRule extends AbstractFraudRule {
    public NewDeviceRule() { super("NEW_DEVICE"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        if (x.deviceFirstSeen() == null) return hit("The simulated device \"" + x.device() + "\" was never used before.");
        long hours = Math.max(0, Duration.between(x.deviceFirstSeen(), x.time()).toHours());
        String text = "The simulated device \"" + x.device() + "\" is known for " + (hours < 48 ? hours + " hours." : hours / 24 + " days.");
        return hours < c.threshold().longValue() ? hit(text) : ok(text);
    }
}
