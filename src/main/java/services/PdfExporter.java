package services;

import model.Report;
import model.enums.ExportFormat;
import model.enums.ReportType;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import util.AppException;
import util.DateTimeUtil;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static services.PdfTools.*;

/**
 * Class diagram: PdfExporter. A real PDF (Apache PDFBox): AeroLine header, report type, airline, period,
 * generation date, summary statistics, the full table over as many A4 pages as needed, a bar chart and page numbers.
 */
public class PdfExporter implements ReportExporter {

    private static final float W = PDRectangle.A4.getWidth();
    private static final float H = PDRectangle.A4.getHeight();
    private static final float M = 40;
    private static final float ROW = 18;

    private final File target;

    public PdfExporter(File target) {
        this.target = target;
    }

    @Override
    public File export(Report r) {
        return PdfTools.save(build(r), target);
    }

    @Override
    public ExportFormat getFormat() {
        return ExportFormat.PDF;
    }

    /** The PDF bytes (also used for the preview). */
    public static byte[] build(Report r) {
        try (PDDocument doc = new PDDocument()) {
            new Writer(doc, r).write();
            numberPages(doc, "AeroLine Flight Reservation System - " + safe(r.getTitle()));
            return toBytes(doc);
        } catch (IOException e) {
            throw new AppException("The PDF report could not be created: " + e.getMessage());
        }
    }

    /** Summary lines for the report type, from the same values as the chart. */
    static List<String[]> summary(Report r) {
        List<Double> v = r.getChartValues();
        List<String[]> s = new ArrayList<>();
        s.add(new String[]{"Rows", String.valueOf(r.getRows().size())});
        if (v.isEmpty()) {
            return s;
        }
        double total = v.stream().mapToDouble(Double::doubleValue).sum();
        int best = 0;
        for (int i = 1; i < v.size(); i++) {
            if (v.get(i) > v.get(best)) {
                best = i;
            }
        }
        String top = r.getChartLabels().get(best);
        if (r.getReportType() == ReportType.OCCUPANCY) {
            s.add(new String[]{"Average occupancy", String.format("%.1f %%", total / v.size())});
            s.add(new String[]{"Highest occupancy", String.format("%s (%.1f %%)", top, v.get(best))});
        } else if (r.getReportType() == ReportType.REVENUE) {
            int reservations = r.getRows().stream().mapToInt(row -> Integer.parseInt(row.get(1))).sum();
            s.add(new String[]{"Total reservations", String.valueOf(reservations)});
            s.add(new String[]{"Total revenue", String.format("PKR %,.0f", total)});
            s.add(new String[]{"Top route", String.format("%s (PKR %,.0f)", top, v.get(best))});
        } else {
            s.add(new String[]{"Total flight movements", String.format("%,.0f", total)});
            s.add(new String[]{"Busiest airport", String.format("%s (%,.0f)", top, v.get(best))});
        }
        return s;
    }

    /** Keeps the current page and y position while the document is written. */
    private static final class Writer {
        private final PDDocument doc;
        private final Report r;
        private PDPageContentStream cs;
        private float y;

        Writer(PDDocument doc, Report r) {
            this.doc = doc;
            this.r = r;
        }

        void write() throws IOException {
            newPage(true);
            details();
            table();
            chart();
            cs.close();
        }

        private void newPage(boolean first) throws IOException {
            if (cs != null) {
                cs.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            cs = new PDPageContentStream(doc, page);
            rect(cs, NAVY, 0, H - (first ? 70 : 40), W, first ? 70 : 40);
            text(cs, BOLD, first ? 22 : 13, Color.WHITE, M, H - (first ? 38 : 26), "AeroLine");
            text(cs, REGULAR, 9, new Color(0xC9, 0xD6, 0xEA), M + (first ? 110 : 70), H - (first ? 38 : 26),
                    "Flight Reservation System  |  " + r.getTitle());
            y = H - (first ? 100 : 60);
        }

        private void ensure(float needed) throws IOException {
            if (y - needed < M + 20) {
                newPage(false);
            }
        }

        private void details() throws IOException {
            text(cs, BOLD, 18, TEXT, M, y, r.getTitle());
            y -= 24;
            String[][] meta = {
                    {"Report type", r.getReportType().toString()},
                    {"Airline", r.getAirlineName()},
                    {"Period", DateTimeUtil.date(r.getDateFrom()) + "  to  " + DateTimeUtil.date(r.getDateTo())},
                    {"Generated", DateTimeUtil.dateTime(r.getGeneratedDate())},
                    {"Report id", r.getReportId() > 0 ? String.valueOf(r.getReportId()) : "-"}};
            rect(cs, PALE, M, y - meta.length * 15 - 6, W - 2 * M, meta.length * 15 + 12);
            y -= 8;
            for (String[] m : meta) {
                text(cs, REGULAR, 10, MUTED, M + 10, y, m[0]);
                text(cs, BOLD, 10, TEXT, M + 110, y, m[1]);
                y -= 15;
            }
            y -= 16;
            text(cs, BOLD, 12, TEXT, M, y, "Summary");
            y -= 16;
            for (String[] s : summary(r)) {
                text(cs, REGULAR, 10, MUTED, M + 10, y, s[0]);
                text(cs, BOLD, 10, BLUE, M + 160, y, s[1]);
                y -= 14;
            }
            y -= 14;
        }

        private void table() throws IOException {
            text(cs, BOLD, 12, TEXT, M, y, "Details");
            y -= 10;
            float colW = (W - 2 * M) / Math.max(1, r.getColumns().size());
            header(colW);
            int i = 0;
            for (List<String> row : r.getRows()) {
                if (y - ROW < M + 20) {
                    newPage(false);
                    header(colW);
                }
                if (i++ % 2 == 1) {
                    rect(cs, new Color(0xF4, 0xF7, 0xFC), M, y - ROW, W - 2 * M, ROW);
                }
                for (int c = 0; c < row.size() && c < r.getColumns().size(); c++) {
                    text(cs, REGULAR, 9, TEXT, M + c * colW + 5, y - 12, fit(REGULAR, 9, row.get(c), colW - 10));
                }
                y -= ROW;
            }
            y -= 20;
        }

        private void header(float colW) throws IOException {
            rect(cs, BLUE, M, y - ROW, W - 2 * M, ROW);
            for (int c = 0; c < r.getColumns().size(); c++) {
                text(cs, BOLD, 9, Color.WHITE, M + c * colW + 5, y - 12, fit(BOLD, 9, r.getColumns().get(c), colW - 10));
            }
            y -= ROW;
        }

        private void chart() throws IOException {
            List<String> labels = r.getChartLabels();
            if (labels.isEmpty()) {
                return;
            }
            int n = Math.min(labels.size(), 15);
            ensure(40 + n * 18f);
            text(cs, BOLD, 12, TEXT, M, y, "Chart" + (labels.size() > n ? " (top " + n + ")" : ""));
            y -= 20;
            double max = r.getChartValues().stream().mapToDouble(Double::doubleValue).max().orElse(1);
            float barMax = W - 2 * M - 210;
            for (int i = 0; i < n; i++) {
                double v = r.getChartValues().get(i);
                float w = (float) (max <= 0 ? 0 : v / max * barMax);
                text(cs, REGULAR, 9, TEXT, M, y - 9, fit(REGULAR, 9, labels.get(i), 140));
                rect(cs, BLUE, M + 150, y - 12, Math.max(1, w), 11);
                text(cs, REGULAR, 9, MUTED, M + 156 + w, y - 9, String.format("%,.1f", v));
                y -= 18;
            }
        }
    }
}
