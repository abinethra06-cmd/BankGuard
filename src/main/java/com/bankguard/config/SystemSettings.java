package com.bankguard.config;

import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.AccountType;
import com.bankguard.model.Setting;
import com.bankguard.security.LockPolicy;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Typed view of the table system_settings. It is read again for each operation, so changes work at once. */
public final class SystemSettings {
    private final Map<String, BigDecimal> values;

    public SystemSettings(Map<String, BigDecimal> values) { this.values = values; }

    public static SystemSettings of(List<Setting> rows) { return new SystemSettings(rows.stream().collect(Collectors.toMap(Setting::key, Setting::value))); }

    private BigDecimal get(String key) {
        BigDecimal v = values.get(key);
        if (v == null) throw new IllegalStateException("The setting " + key + " is missing in system_settings.");
        return v;
    }

    public BigDecimal perTransaction() { return get("limit.per_transaction"); }
    public BigDecimal dailyWithdrawal() { return get("limit.daily_withdrawal"); }
    public BigDecimal dailyTransfer() { return get("limit.daily_transfer"); }
    public BigDecimal maxDeposit() { return get("limit.deposit"); }
    public BigDecimal minimumBalance(AccountType type) { return get(type == AccountType.SAVINGS ? "minimum.savings" : "minimum.current"); }
    public RiskThresholds risk() { return new RiskThresholds(get("risk.medium").intValue(), get("risk.high").intValue(), get("risk.critical").intValue()); }
    public LockPolicy lockPolicy() { return new LockPolicy(get("login.max_attempts").intValue(), Duration.ofMinutes(get("login.lock_minutes").longValue())); }
    public Duration sessionTimeout() { return Duration.ofMinutes(get("session.timeout_minutes").longValue()); }
    public Duration verificationTime() { return Duration.ofMinutes(get("verification.minutes").longValue()); }
}
