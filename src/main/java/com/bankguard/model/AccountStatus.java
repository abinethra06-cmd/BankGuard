package com.bankguard.model;

import java.util.Set;

/** Life of a bank account. Only the listed steps are allowed. */
public enum AccountStatus {
    PENDING, ACTIVE, FROZEN, INACTIVE, REJECTED;

    private Set<AccountStatus> next() {
        return switch (this) {
            case PENDING -> Set.of(ACTIVE, REJECTED);
            case ACTIVE -> Set.of(FROZEN, INACTIVE);
            case FROZEN -> Set.of(ACTIVE, INACTIVE);
            case INACTIVE -> Set.of(ACTIVE);
            case REJECTED -> Set.of();
        };
    }

    public boolean canBecome(AccountStatus target) { return next().contains(target); }
}
