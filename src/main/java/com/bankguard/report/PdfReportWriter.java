package com.bankguard.report;

import com.bankguard.util.Dates;
import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

/** Branded A4 report with key numbers, a table that continues on new pages, and page numbers. */
public final class PdfReportWriter extends ReportWriter {
    private static final Color NAVY = new Color(0x0B2545);
    private static final Color TEAL = new Color(0x0E8C7F);
    private static final Color INK = new Color(0x1B2B3F);
    private static final Color MUTED = new Color(0x5B6B7F);
    private static final Color STRIPE = new Color(0xF3F6F9);
    private static final Color LINE = new Color(0xD5DDE6);
    private static final float MARGIN = 36;
    private static final float BOTTOM = 48;

    @Override public void write(ReportData d, OutputStream out) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            new Layout(doc, d).build();
            doc.save(out);
        }
    }

    /** State of one document while it is drawn. y counts from the bottom of the page. */
    private static final class Layout {
        private final PDDocument doc;
        private final ReportData d;
        private final PDFont regular;
        private final PDFont bold;
        private final PDRectangle size;
        private final float width;
        private PDPageContentStream s;
        private float y;

        Layout(PDDocument doc, ReportData d) throws IOException {
            this.doc = doc;
            this.d = d;
            regular = font(doc, "NotoSans-Regular.ttf");   // embedded font with the rupee sign
            bold = font(doc, "NotoSans-Bold.ttf");
            size = d.columns().size() > 6 ? new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()) : PDRectangle.A4;
            width = size.getWidth() - 2 * MARGIN;
        }

        private static PDFont font(PDDocument doc, String file) throws IOException {
            try (InputStream in = PdfReportWriter.class.getResourceAsStream("/fonts/" + file)) { return PDType0Font.load(doc, in); }
        }

        void build() throws IOException {
            doc.getDocumentInformation().setTitle("BankGuard " + d.title());
            page();
            banner();
            facts();
            summary();
            table();
            if (d.note() != null) for (String l : wrap(d.note(), regular, 8.5f, width)) { space(13); text(l, MARGIN, regular, 8.5f, MUTED); }
            s.close();
            footers();
        }

        private void page() throws IOException {
            if (s != null) s.close();
            PDPage p = new PDPage(size);
            doc.addPage(p);
            s = new PDPageContentStream(doc, p);
            y = size.getHeight() - MARGIN;
        }

        /** Moves down. Starts a new page if there is no room. */
        private void space(float h) throws IOException {
            if (y - h < BOTTOM) page();
            y -= h;
        }

        private void banner() throws IOException {
            float h = 74;
            box(0, size.getHeight() - h, size.getWidth(), h, NAVY);
            box(0, size.getHeight() - h - 3, size.getWidth(), 3, TEAL);
            shield(MARGIN, size.getHeight() - 57);
            y = size.getHeight() - 37;
            text("BankGuard", MARGIN + 44, bold, 17, Color.WHITE);
            y -= 16;
            text("Smart Banking and Fraud Detection System", MARGIN + 44, regular, 8.5f, new Color(0xC9D6E4));
            String made = "Created " + Dates.format(d.createdAt());
            text(made, size.getWidth() - MARGIN - w(made, regular, 8.5f), regular, 8.5f, new Color(0xC9D6E4));
            y = size.getHeight() - h - 32;
            text(d.title(), MARGIN, bold, 16, INK);
        }

        private void shield(float x, float bottom) throws IOException {
            s.setNonStrokingColor(TEAL);
            s.moveTo(x + 16, bottom + 38);
            s.lineTo(x + 32, bottom + 32);
            s.lineTo(x + 32, bottom + 18);
            s.curveTo(x + 32, bottom + 9, x + 25, bottom + 3, x + 16, bottom);
            s.curveTo(x + 7, bottom + 3, x, bottom + 9, x, bottom + 18);
            s.lineTo(x, bottom + 32);
            s.closePath();
            s.fill();
            s.setStrokingColor(Color.WHITE);
            s.setLineWidth(3);
            s.moveTo(x + 9, bottom + 19);
            s.lineTo(x + 14, bottom + 13);
            s.lineTo(x + 24, bottom + 25);
            s.stroke();
        }

        private void facts() throws IOException {
            List<String[]> all = new ArrayList<>(d.facts());
            all.add(new String[]{"Created by", d.createdBy()});
            for (String[] f : all) {
                space(15);
                text(f[0], MARGIN, regular, 9, MUTED);
                text(fit(f[1], bold, 9, width - 110), MARGIN + 110, bold, 9, INK);
            }
        }

        private void summary() throws IOException {
            if (d.summary().isEmpty()) return;
            int perRow = Math.min(4, d.summary().size());
            float gap = 8;
            float cell = (width - gap * (perRow - 1)) / perRow;
            space(12);
            for (int i = 0; i < d.summary().size(); i++) {
                if (i % perRow == 0) space(46);
                String[] f = d.summary().get(i);
                float x = MARGIN + (i % perRow) * (cell + gap);
                box(x, y, cell, 40, STRIPE);
                box(x, y, 2.5f, 40, TEAL);
                float keep = y;
                y = keep + 25;
                text(fit(f[0], regular, 8, cell - 16), x + 10, regular, 8, MUTED);
                y = keep + 10;
                text(fit(f[1], bold, 11.5f, cell - 16), x + 10, bold, 11.5f, INK);
                y = keep;
            }
        }

        private void table() throws IOException {
            double total = d.columns().stream().mapToDouble(ReportData.Column::width).sum();
            float[] w = new float[d.columns().size()];
            for (int i = 0; i < w.length; i++) w[i] = (float) (d.columns().get(i).width() / total * width);
            space(14);
            header(w);
            if (d.rows().isEmpty()) { space(22); text("No entries for this selection.", MARGIN + 5, regular, 9, MUTED); }
            int n = 0;
            for (List<String> row : d.rows()) {
                List<List<String>> cells = new ArrayList<>();
                int lines = 1;
                for (int i = 0; i < w.length; i++) {
                    List<String> c = wrap(row.get(i), regular, 8, w[i] - 10);
                    cells.add(c);
                    lines = Math.max(lines, c.size());
                }
                float h = lines * 11 + 7;
                if (y - h < BOTTOM) { page(); header(w); }
                y -= h;
                if (n++ % 2 == 1) box(MARGIN, y, width, h, STRIPE);
                float top = y + h;
                float x = MARGIN;
                for (int i = 0; i < w.length; i++) {
                    float keep = y;
                    for (int k = 0; k < cells.get(i).size(); k++) {
                        String t = cells.get(i).get(k);
                        y = top - 11.5f - k * 11;
                        text(t, d.columns().get(i).right() ? x + w[i] - 5 - w(t, regular, 8) : x + 5, regular, 8, INK);
                    }
                    y = keep;
                    x += w[i];
                }
            }
            s.setStrokingColor(LINE);
            s.setLineWidth(0.7f);
            s.moveTo(MARGIN, y);
            s.lineTo(MARGIN + width, y);
            s.stroke();
        }

        private void header(float[] w) throws IOException {
            space(20);
            box(MARGIN, y, width, 20, NAVY);
            float x = MARGIN;
            y += 7;
            for (int i = 0; i < w.length; i++) {
                String t = fit(d.columns().get(i).name(), bold, 8, w[i] - 10);
                text(t, d.columns().get(i).right() ? x + w[i] - 5 - w(t, bold, 8) : x + 5, bold, 8, Color.WHITE);
                x += w[i];
            }
            y -= 7;
        }

        private void footers() throws IOException {
            int n = doc.getNumberOfPages();
            for (int i = 0; i < n; i++) {
                try (PDPageContentStream f = new PDPageContentStream(doc, doc.getPage(i), PDPageContentStream.AppendMode.APPEND, true, true)) {
                    s = f;
                    y = 26;
                    text("Educational simulation. All customers, accounts and amounts are fictional.", MARGIN, regular, 7.5f, MUTED);
                    String t = "Page " + (i + 1) + " of " + n;
                    text(t, size.getWidth() - MARGIN - w(t, regular, 7.5f), regular, 7.5f, MUTED);
                }
            }
        }

        private void box(float x, float bottom, float w, float h, Color c) throws IOException {
            s.setNonStrokingColor(c);
            s.addRect(x, bottom, w, h);
            s.fill();
        }

        private void text(String t, float x, PDFont f, float fontSize, Color c) throws IOException {
            s.beginText();
            s.setFont(f, fontSize);
            s.setNonStrokingColor(c);
            s.newLineAtOffset(x, y);
            s.showText(clean(t, f));
            s.endText();
        }

        private static float w(String t, PDFont f, float fontSize) throws IOException { return f.getStringWidth(clean(t, f)) / 1000 * fontSize; }

        /** The font has no emoji or Tamil letters, for example. Unknown characters become a question mark instead of an error. */
        private static String clean(String t, PDFont f) {
            StringBuilder b = new StringBuilder();
            t.replaceAll("[\\r\\n\\t]", " ").codePoints().forEach(cp -> {
                String c = Character.toString(cp);
                try {
                    f.encode(c);
                    b.append(c);
                } catch (IOException | IllegalArgumentException e) {
                    b.append('?');
                }
            });
            return b.toString();
        }

        private static String fit(String t, PDFont f, float fontSize, float max) throws IOException {
            if (w(t, f, fontSize) <= max) return t;
            String cut = t;
            while (!cut.isEmpty() && w(cut + "…", f, fontSize) > max) cut = cut.substring(0, cut.length() - 1);
            return cut + "…";
        }

        private static List<String> wrap(String value, PDFont f, float fontSize, float max) throws IOException {
            List<String> lines = new ArrayList<>();
            String current = "";
            for (String word : (value == null ? "" : value).split(" ")) {
                String longer = current.isEmpty() ? word : current + " " + word;
                if (w(longer, f, fontSize) <= max) { current = longer; continue; }
                if (!current.isEmpty()) lines.add(current);
                while (w(word, f, fontSize) > max && word.length() > 1) {   // a single long word is broken
                    int n = word.length() - 1;
                    while (n > 1 && w(word.substring(0, n), f, fontSize) > max) n--;
                    lines.add(word.substring(0, n));
                    word = word.substring(n);
                }
                current = word;
            }
            lines.add(current);
            return lines;
        }
    }
}
