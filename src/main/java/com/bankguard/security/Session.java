package com.bankguard.security;

import com.bankguard.model.Role;

/**
 * Proof of a login. Only {@link SessionManager} can create one, because the constructor is package-private.
 * Services ask the manager whether it is still valid.
 */
public final class Session {
    private final long userId;
    private final Long customerId;
    private final Role role;
    private final String name;
    private final String email;
    private final String device;

    Session(long userId, Long customerId, Role role, String name, String email, String device) {
        this.userId = userId;
        this.customerId = customerId;
        this.role = role;
        this.name = name;
        this.email = email;
        this.device = device;
    }

    public long userId() { return userId; }
    /** Null for administrators and analysts. */
    public Long customerId() { return customerId; }
    public Role role() { return role; }
    public String name() { return name; }
    public String email() { return email; }
    /** Simulated device that was picked on the login page. */
    public String device() { return device; }
}
