package com.bankguard.report;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class ReportWriterTest {
    private static ReportData data(int rows) {
        return new ReportData("Test report", "Tester", Instant.parse("2026-06-15T10:00:00Z"), List.<String[]>of(new String[]{"Account", "XXXX XXXX 1234"}), List.<String[]>of(new String[]{"Total", "₹1,25,000.00"}),
                List.of(ReportData.Column.text("Name", 2), ReportData.Column.number("Amount", 1)), IntStream.range(0, rows).mapToObj(i -> List.of("Row " + i + " தமிழ் 😀", "₹" + i + ".00")).toList(), "End");
    }

    private static byte[] write(ReportWriter w, ReportData d) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        w.write(d, out);
        return out.toByteArray();
    }

    @Test void pdfContainsTheRupeeSignAndPageNumbers() throws IOException {
        try (PDDocument pdf = PDDocument.load(write(new PdfReportWriter(), data(120)))) {
            assertTrue(pdf.getNumberOfPages() > 1);
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("BankGuard"));
            assertTrue(text.contains("₹1,25,000.00"));
            assertTrue(text.contains("Page 2 of " + pdf.getNumberOfPages()));
            assertTrue(text.contains("Row 119"));
        }
    }

    @Test void emptyPdfSaysSo() throws IOException {
        try (PDDocument pdf = PDDocument.load(write(new PdfReportWriter(), data(0)))) { assertTrue(new PDFTextStripper().getText(pdf).contains("No entries for this selection.")); }
    }

    @Test void csvStopsFormulas() {
        assertEquals("\"'=1+1\"", CsvReportWriter.cell("=1+1"));
        assertEquals("\"'@SUM(A1)\"", CsvReportWriter.cell("@SUM(A1)"));
        assertEquals("\"'+cmd\"", CsvReportWriter.cell("+cmd"));
        assertEquals("\"-15.50\"", CsvReportWriter.cell("-15.50"));
        assertEquals("\"say \"\"hi\"\", ok\"", CsvReportWriter.cell("say \"hi\", ok"));
        assertEquals("\"\"", CsvReportWriter.cell(null));
    }

    @Test void csvIsUtf8WithAMarkForExcel() throws IOException {
        String text = new String(write(new CsvReportWriter(), data(1)), StandardCharsets.UTF_8);
        assertTrue(text.startsWith("\uFEFF"));
        assertTrue(text.contains("₹1,25,000.00"));
    }

    @Test void savesByFileName() throws IOException {
        Path folder = Files.createTempDirectory("bankguard-test");
        Path pdf = folder.resolve("a.pdf");
        Path csv = folder.resolve("a.CSV");
        ReportWriter.forFile(pdf).save(data(1), pdf);
        ReportWriter.forFile(csv).save(data(1), csv);
        assertEquals("%PDF", new String(Files.readAllBytes(pdf), 0, 4, StandardCharsets.ISO_8859_1));
        assertEquals(2, folder.toFile().list().length);   // no temporary files are left
        Files.delete(pdf);
        Files.delete(csv);
        Files.delete(folder);
    }
}
