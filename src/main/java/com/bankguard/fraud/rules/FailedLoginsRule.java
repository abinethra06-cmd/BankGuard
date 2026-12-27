package com.bankguard.fraud.rules;

import com.bankguard.fraud.engine.FraudContext;
import com.bankguard.model.RuleConfig;
import java.time.Instant;

/** Rule 3: somebody entered wrong passwords shortly before this transaction. */
public final class FailedLoginsRule extends AbstractFraudRule {
    public FailedLoginsRule() { super("FAILED_LOGINS"); }

    @Override protected Finding check(FraudContext x, RuleConfig c) {
        Instant from = x.time().minusSeconds(c.windowMinutes() * 60L);
        long failed = x.failedLogins().stream().filter(t -> !t.isBefore(from) && !t.isAfter(x.time())).count();
        String text = failed + " failed logins in the last " + duration(c.windowMinutes()) + " (limit " + plain(c.threshold()) + ").";
        return failed >= c.threshold().intValue() ? hit(text) : ok(text);
    }
}
