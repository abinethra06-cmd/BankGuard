package com.bankguard;

import com.bankguard.config.AppConfig;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** A clock that moves only when the test says so. Time-based rules become repeatable. */
public final class TestClock extends Clock {
    private Instant now;

    public TestClock(Instant start) { now = start; }

    /** @param local Indian time, for example 2026-06-15T14:00 */
    public static TestClock at(String local) { return new TestClock(LocalDateTime.parse(local).atZone(AppConfig.ZONE).toInstant()); }

    public void advance(Duration d) { now = now.plus(d); }
    public void set(Instant time) { now = time; }
    @Override public Instant instant() { return now; }
    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
}
