package services;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.printing.PDFPageable;
import org.apache.pdfbox.rendering.PDFRenderer;
import util.AppException;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/** Shared PDF helpers (Apache PDFBox): drawing text, page numbers, preview images, saving and printing. */
public final class PdfTools {

    public static final PDFont REGULAR = PDType1Font.HELVETICA;
    public static final PDFont BOLD = PDType1Font.HELVETICA_BOLD;
    public static final Color NAVY = new Color(0x17, 0x2B, 0x4D);
    public static final Color BLUE = new Color(0x34, 0x78, 0xD4);
    public static final Color PALE = new Color(0xE8, 0xF1, 0xFF);
    public static final Color MUTED = new Color(0x78, 0x86, 0x9B);
    public static final Color TEXT = new Color(0x17, 0x20, 0x33);

    private PdfTools() {
    }

    /** Standard PDF fonts only cover Latin-1; anything else is replaced so the PDF never fails to write. */
    public static String safe(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (char ch : s.replace('→', '>').replace('–', '-').replace('—', '-').toCharArray()) {
            sb.append(ch < 32 ? ' ' : (ch > 255 ? '?' : ch));
        }
        return sb.toString();
    }

    public static float width(PDFont font, float size, String s) {
        try {
            return font.getStringWidth(safe(s)) / 1000f * size;
        } catch (IOException e) {
            return s.length() * size * 0.5f;
        }
    }

    /** Shortens the text with "..." until it fits the width. */
    public static String fit(PDFont font, float size, String s, float maxWidth) {
        String v = safe(s);
        if (width(font, size, v) <= maxWidth) {
            return v;
        }
        while (v.length() > 1 && width(font, size, v + "...") > maxWidth) {
            v = v.substring(0, v.length() - 1);
        }
        return v + "...";
    }

    public static void text(PDPageContentStream cs, PDFont font, float size, Color color, float x, float y, String s)
            throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.setNonStrokingColor(color);
        cs.newLineAtOffset(x, y);
        cs.showText(safe(s));
        cs.endText();
    }

    public static void rect(PDPageContentStream cs, Color fill, float x, float y, float w, float h) throws IOException {
        cs.setNonStrokingColor(fill);
        cs.addRect(x, y, w, h);
        cs.fill();
    }

    /** "Page i of n" and a footer line on every page; done last, when the page count is known. */
    public static void numberPages(PDDocument doc, String footer) throws IOException {
        int n = doc.getNumberOfPages();
        for (int i = 0; i < n; i++) {
            PDPage page = doc.getPage(i);
            float w = page.getMediaBox().getWidth();
            try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND,
                    true, true)) {
                text(cs, REGULAR, 8, MUTED, 40, 24, footer);
                String label = "Page " + (i + 1) + " of " + n;
                text(cs, REGULAR, 8, MUTED, w - 40 - width(REGULAR, 8, label), 24, label);
            }
        }
    }

    public static byte[] toBytes(PDDocument doc) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }

    public static File save(byte[] pdf, File target) {
        try {
            Files.write(target.toPath(), pdf);
            return target;
        } catch (IOException e) {
            throw new AppException("The PDF could not be saved. Check the location and try again.");
        }
    }

    /** First page as an image for the on-screen preview. */
    public static BufferedImage preview(byte[] pdf, float dpi) {
        try (PDDocument doc = PDDocument.load(pdf)) {
            return new PDFRenderer(doc).renderImageWithDPI(0, dpi);
        } catch (IOException e) {
            throw new AppException("The PDF preview could not be created.");
        }
    }

    /** Opens the system print dialog; false when the user cancelled. */
    public static boolean print(byte[] pdf, String jobName) {
        try (PDDocument doc = PDDocument.load(pdf)) {
            PrinterJob job = PrinterJob.getPrinterJob();
            job.setJobName(jobName);
            job.setPageable(new PDFPageable(doc));
            if (!job.printDialog()) {
                return false;
            }
            job.print();
            return true;
        } catch (IOException | PrinterException e) {
            throw new AppException("Printing failed: " + e.getMessage());
        }
    }
}
