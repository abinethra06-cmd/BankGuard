package com.bankguard.fraud.scoring;

import com.bankguard.exception.ValidationException;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.TransactionStatus;

/** Borders between the four risk categories. */
public record RiskThresholds(int medium, int high, int critical) {
    public static final RiskThresholds DEFAULT = new RiskThresholds(30, 60, 80);

    public RiskThresholds {
        if (medium < 1 || medium >= high || high >= critical || critical > 100)
            throw new ValidationException("The risk borders must rise: medium, then high, then critical, all between 1 and 100.");
    }

    public RiskCategory category(int score) {
        return score >= critical ? RiskCategory.CRITICAL : score >= high ? RiskCategory.HIGH : score >= medium ? RiskCategory.MEDIUM : RiskCategory.LOW;
    }

    /** What the system does with a transaction of this category. */
    public static TransactionStatus decision(RiskCategory category) {
        return switch (category) {
            case LOW -> TransactionStatus.APPROVED;
            case MEDIUM -> TransactionStatus.VERIFICATION_REQUIRED;
            case HIGH -> TransactionStatus.PENDING_REVIEW;
            case CRITICAL -> TransactionStatus.BLOCKED;
        };
    }

    public static String action(RiskCategory category) {
        return switch (category) {
            case LOW -> "Approve. No further step is needed.";
            case MEDIUM -> "Ask the customer for the simulated verification code.";
            case HIGH -> "Hold the money movement until a fraud analyst decides.";
            case CRITICAL -> "Block the transaction and investigate the alert.";
        };
    }
}
