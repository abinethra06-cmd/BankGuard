package com.bankguard.dto;

import com.bankguard.model.RiskCategory;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Search values for transactions. Null or empty means: no filter. */
public record TransactionFilter(String text, TransactionType type, TransactionStatus status, RiskCategory category,
                                LocalDate from, LocalDate to, BigDecimal minAmount, BigDecimal maxAmount, Sort sort) {
    /** Fixed ORDER BY texts. User input never reaches the SQL text. */
    public enum Sort {
        NEWEST("Newest first", "t.created_at DESC, t.id DESC"), OLDEST("Oldest first", "t.created_at, t.id"),
        AMOUNT_HIGH("Highest amount", "t.amount DESC, t.id DESC"), AMOUNT_LOW("Lowest amount", "t.amount, t.id"),
        RISK("Highest risk", "t.risk_score DESC, t.id DESC");
        private final String label;
        private final String sql;
        Sort(String label, String sql) { this.label = label; this.sql = sql; }
        public String sql() { return sql; }
        @Override public String toString() { return label; }
    }

    public static TransactionFilter none() { return new TransactionFilter(null, null, null, null, null, null, null, null, Sort.NEWEST); }
}
