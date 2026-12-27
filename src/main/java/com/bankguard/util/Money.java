package com.bankguard.util;

import com.bankguard.exception.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Rupee amounts. Always BigDecimal: double cannot store 0.10 exactly. */
public final class Money {
    private static final BigDecimal MAX = new BigDecimal("99999999999999999.99");

    private Money() { }

    /** Reads user input such as "1,25,000.50" or "₹500". */
    public static BigDecimal parse(String text) {
        String t = text == null ? "" : text.replace("₹", "").replace(",", "").strip();
        if (t.isEmpty()) throw new ValidationException("Enter an amount.");
        if (!t.matches("-?\\d{1,17}(\\.\\d{1,2})?")) throw new ValidationException("Enter the amount as a number with at most two decimals, for example 1500.50.");
        return positive(new BigDecimal(t));
    }

    public static BigDecimal positive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) throw new ValidationException("The amount must be greater than zero.");
        if (amount.stripTrailingZeros().scale() > 2) throw new ValidationException("The amount can have at most two decimals.");
        if (amount.compareTo(MAX) > 0) throw new ValidationException("The amount is too large.");
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    /** Indian grouping: 12,34,567.80 */
    public static String format(BigDecimal amount) {
        BigDecimal v = (amount == null ? BigDecimal.ZERO : amount).setScale(2, RoundingMode.HALF_UP);
        String[] parts = v.abs().toPlainString().split("\\.");
        return (v.signum() < 0 ? "-₹" : "₹") + group(parts[0]) + "." + parts[1];
    }

    /** Short form for charts and cards: ₹1.2 L, ₹3.4 Cr. */
    public static String compact(BigDecimal amount) {
        BigDecimal v = amount == null ? BigDecimal.ZERO : amount;
        if (v.abs().compareTo(new BigDecimal(10_000_000)) >= 0) return "₹" + v.divide(new BigDecimal(10_000_000), 2, RoundingMode.HALF_UP) + " Cr";
        if (v.abs().compareTo(new BigDecimal(100_000)) >= 0) return "₹" + v.divide(new BigDecimal(100_000), 2, RoundingMode.HALF_UP) + " L";
        return "₹" + group(v.setScale(0, RoundingMode.HALF_UP).toPlainString());
    }

    private static String group(String digits) {
        int cut = digits.length() - 3;
        return cut <= 0 ? digits : digits.substring(0, cut).replaceAll("\\B(?=(\\d{2})+$)", ",") + "," + digits.substring(cut);
    }
}
