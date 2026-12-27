package com.bankguard.security;

import com.bankguard.exception.AuthenticationException;
import com.bankguard.exception.AuthorizationException;
import com.bankguard.model.Role;
import com.bankguard.model.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Knows all valid sessions, ends them after inactivity and checks roles. Every service method calls {@link #require}. */
public final class SessionManager {
    private final Clock clock;
    private final Map<Session, Instant> lastActivity = new ConcurrentHashMap<>();
    private volatile Duration timeout = Duration.ofMinutes(10);

    public SessionManager(Clock clock) { this.clock = clock; }

    public void setTimeout(Duration timeout) { this.timeout = timeout; }

    public Session open(User user, Long customerId, String device) {
        Session s = new Session(user.id(), customerId, user.role(), user.fullName(), user.email(), device);
        lastActivity.put(s, clock.instant());
        return s;
    }

    /** Called for mouse and keyboard activity. */
    public void touch(Session s) { lastActivity.computeIfPresent(s, (k, v) -> expired(v) ? v : clock.instant()); }

    public boolean isActive(Session s) {
        Instant last = s == null ? null : lastActivity.get(s);
        return last != null && !expired(last);
    }

    private boolean expired(Instant last) { return Duration.between(last, clock.instant()).compareTo(timeout) >= 0; }

    public void close(Session s) { lastActivity.remove(s); }

    /** Stops the call unless the session is valid and has one of the roles. */
    public void require(Session s, Role... allowed) {
        if (!isActive(s)) throw new AuthenticationException("Your session has ended. Log in again.");
        for (Role r : allowed) if (r == s.role()) return;
        throw new AuthorizationException("Your role (" + s.role().label() + ") does not allow this action.");
    }

    /** A customer may only touch own records. */
    public void requireOwner(Session s, long customerId) {
        if (s.customerId() == null || s.customerId() != customerId) throw new AuthorizationException("This record belongs to another customer.");
    }
}
