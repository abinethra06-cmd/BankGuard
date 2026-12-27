package com.bankguard.report;

import com.bankguard.util.Dates;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/** CSV for Excel or LibreOffice. */
public final class CsvReportWriter extends ReportWriter {
    @Override public void write(ReportData d, OutputStream out) throws IOException {
        StringBuilder b = new StringBuilder("\uFEFF");   // tells Excel that the file is UTF-8, so ₹ stays readable
        line(b, List.of("BankGuard", d.title()));
        line(b, List.of("Created", Dates.format(d.createdAt()), "By", d.createdBy()));
        d.facts().forEach(f -> line(b, List.of(f)));
        d.summary().forEach(f -> line(b, List.of(f)));
        b.append("\r\n");
        line(b, d.columns().stream().map(ReportData.Column::name).toList());
        d.rows().forEach(r -> line(b, r));
        if (d.note() != null) line(b, List.of(d.note()));
        out.write(b.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void line(StringBuilder b, List<String> values) {
        b.append(values.stream().map(CsvReportWriter::cell).collect(Collectors.joining(","))).append("\r\n");
    }

    /**
     * Quotes a value. A text that starts with =, +, - or @ would run as a formula in a spreadsheet,
     * so it gets a leading apostrophe. Plain negative numbers stay numbers.
     */
    public static String cell(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && "=+-@\t\r\n".indexOf(v.charAt(0)) >= 0 && !v.matches("-?\\d+(\\.\\d+)?")) v = "'" + v;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
