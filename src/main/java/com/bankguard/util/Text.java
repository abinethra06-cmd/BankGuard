package com.bankguard.util;

/** Small text helpers. */
public final class Text {
    private Text() { }

    /** UNDER_INVESTIGATION becomes "Under investigation". */
    public static String label(Object value) {
        if (value == null) return "–";
        String s = value.toString().replace('_', ' ').toLowerCase();
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static String orDash(String s) { return s == null || s.isBlank() ? "–" : s; }

    public static String cut(String s, int max) { return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…"; }

    /** Makes %, _ and the escape sign harmless inside a LIKE search. */
    public static String like(String s) { return "%" + s.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"; }
}
