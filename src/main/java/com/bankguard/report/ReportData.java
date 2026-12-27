package com.bankguard.report;

import java.time.Instant;
import java.util.List;

/**
 * Content of a report, independent of PDF or CSV.
 *
 * @param facts   label and value pairs at the top
 * @param summary label and value pairs that are shown as key numbers
 * @param note    a remark under the table, or null
 */
public record ReportData(String title, String createdBy, Instant createdAt, List<String[]> facts, List<String[]> summary, List<Column> columns, List<List<String>> rows, String note) {
    /** @param width relative width, for example 2 is twice as wide as 1 */
    public record Column(String name, double width, boolean right) {
        public static Column text(String name, double width) { return new Column(name, width, false); }
        public static Column number(String name, double width) { return new Column(name, width, true); }
    }
}
