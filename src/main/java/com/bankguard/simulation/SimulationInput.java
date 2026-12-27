package com.bankguard.simulation;

import com.bankguard.util.Money;
import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * Values of the laboratory form. Everything is invented data.
 *
 * @param transactionsLast10Minutes earlier transactions right before this one (frequency)
 * @param beneficiaryAgeHours       null if the receiver is not a saved beneficiary
 */
public record SimulationInput(String scenario, BigDecimal amount, int transactionsLast10Minutes, String location, String device, boolean deviceKnown,
                              Integer beneficiaryAgeHours, LocalTime time, int failedLogins, int receiverAlerts, BigDecimal recentDeposit, int amountsBelowLimit) {
    public String summary() {
        return Money.format(amount) + ", " + time + ", " + location + ", " + device + (deviceKnown ? "" : " (new)") + ", " + transactionsLast10Minutes + " earlier in 10 min, beneficiary "
                + (beneficiaryAgeHours == null ? "not saved" : beneficiaryAgeHours + " h old") + ", " + failedLogins + " failed logins";
    }
}
