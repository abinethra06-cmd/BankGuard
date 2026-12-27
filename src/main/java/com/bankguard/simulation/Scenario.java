package com.bankguard.simulation;

import java.math.BigDecimal;
import java.time.LocalTime;

/** The ten predefined scenarios. Each one is only a set of start values. The result always comes from the real rules. */
public enum Scenario {
    NORMAL("Normal transaction", "A usual amount, place, device and time.", "1800", 0, "Chennai", "Personal laptop", true, 2400, 14, 0, 0, "0", 0),
    LARGE("Large suspicious transaction", "Far more than this customer normally spends.", "45000", 0, "Chennai", "Personal laptop", true, 2400, 14, 0, 0, "0", 0),
    RAPID("Rapid multiple transactions", "Five transactions within ten minutes.", "2200", 5, "Chennai", "Personal laptop", true, 2400, 15, 0, 0, "0", 0),
    LOCATION("Unusual location", "The simulated location is far away from all earlier ones.", "3000", 0, "Dubai", "Personal laptop", true, 2400, 13, 0, 0, "0", 0),
    DEVICE("New device", "The simulated device was never used before.", "2500", 0, "Chennai", "Unknown device", false, 2400, 12, 0, 0, "0", 0),
    FAILED_LOGINS("Multiple failed logins", "Four wrong passwords shortly before the payment.", "2500", 0, "Chennai", "Personal laptop", true, 2400, 12, 4, 0, "0", 0),
    NEW_BENEFICIARY("New beneficiary fraud", "A high amount to a receiver added one hour ago.", "40000", 0, "Chennai", "Personal laptop", true, 1, 16, 0, 1, "0", 0),
    LIMIT_EVASION("Transaction limit evasion", "Repeated amounts just below the limit.", "97000", 0, "Chennai", "Personal laptop", true, 2400, 11, 0, 0, "0", 2),
    RAPID_MOVEMENT("Rapid movement of deposited funds", "A large deposit leaves the account almost at once.", "46000", 0, "Chennai", "Personal laptop", true, 2400, 17, 0, 0, "50000", 0),
    COMBINED("Combined critical-risk fraud", "Many warning signs at the same time, at night.", "85000", 5, "Singapore", "Unknown device", false, 1, 2, 4, 3, "90000", 0);

    private final String title;
    private final String hint;
    private final SimulationInput input;

    Scenario(String title, String hint, String amount, int rapid, String location, String device, boolean known, int beneficiaryHours, int hour, int failed, int alerts, String deposit, int nearLimit) {
        this.title = title;
        this.hint = hint;
        this.input = new SimulationInput(title, new BigDecimal(amount), rapid, location, device, known, beneficiaryHours, LocalTime.of(hour, 15), failed, alerts, new BigDecimal(deposit), nearLimit);
    }

    public String title() { return title; }
    public String hint() { return hint; }
    public SimulationInput input() { return input; }
    @Override public String toString() { return title; }
}
