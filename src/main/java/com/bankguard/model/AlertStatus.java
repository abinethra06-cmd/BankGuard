package com.bankguard.model;

import java.util.Set;

/** Steps of an investigation. */
public enum AlertStatus {
    OPEN, ASSIGNED, UNDER_INVESTIGATION, CONFIRMED_FRAUD, FALSE_POSITIVE, RESOLVED;

    public boolean canBecome(AlertStatus target) {
        return (switch (this) {
            case OPEN -> Set.of(ASSIGNED);
            case ASSIGNED -> Set.of(UNDER_INVESTIGATION);
            case UNDER_INVESTIGATION -> Set.of(CONFIRMED_FRAUD, FALSE_POSITIVE);
            case CONFIRMED_FRAUD, FALSE_POSITIVE -> Set.of(RESOLVED);
            case RESOLVED -> Set.<AlertStatus>of();
        }).contains(target);
    }

    public boolean isActive() { return this == OPEN || this == ASSIGNED || this == UNDER_INVESTIGATION; }
}
