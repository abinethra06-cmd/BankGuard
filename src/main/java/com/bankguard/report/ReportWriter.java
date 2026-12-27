package com.bankguard.report;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Common part of all file formats. The subclasses decide how the content looks. */
public abstract class ReportWriter {
    public abstract void write(ReportData data, OutputStream out) throws IOException;

    /** Writes to a temporary file first. A failure never leaves half a report or destroys an existing file. */
    public final void save(ReportData data, Path target) throws IOException {
        Path temporary = Files.createTempFile(target.toAbsolutePath().getParent(), "bankguard", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temporary)) { write(data, out); }
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Factory method: picks the format by the file name. */
    public static ReportWriter forFile(Path file) {
        return file.getFileName().toString().toLowerCase().endsWith(".csv") ? new CsvReportWriter() : new PdfReportWriter();
    }
}
