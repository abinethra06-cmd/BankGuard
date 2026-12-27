package com.bankguard.util;

import com.bankguard.config.AppConfig;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shows stored UTC times in Indian time. */
public final class Dates {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH).withZone(AppConfig.ZONE);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private Dates() { }

    public static String format(Instant time) { return time == null ? "–" : DATE_TIME.format(time); }
    public static String format(LocalDate date) { return date == null ? "–" : DATE.format(date); }
    public static LocalDate date(Instant time) { return time.atZone(AppConfig.ZONE).toLocalDate(); }
    public static Instant startOfDay(LocalDate date) { return date.atStartOfDay(AppConfig.ZONE).toInstant(); }
}
