package com.bankguard.model;

import java.util.EnumSet;
import java.util.Set;

/** States of a transaction. Only two states are open, all others are final. */
public enum TransactionStatus {
    APPROVED, VERIFICATION_REQUIRED, PENDING_REVIEW, BLOCKED, REJECTED, FAILED, CANCELLED;

    private static final Set<TransactionStatus> AFTER_WAITING = EnumSet.of(APPROVED, REJECTED, FAILED, CANCELLED);

    public boolean isOpen() { return this == VERIFICATION_REQUIRED || this == PENDING_REVIEW; }

    /** An approved transaction can never be approved again, because APPROVED has no next state. */
    public boolean canBecome(TransactionStatus target) { return isOpen() && AFTER_WAITING.contains(target); }
}
