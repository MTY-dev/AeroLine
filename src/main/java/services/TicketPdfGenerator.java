package services;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import services.BoardingPassService.BoardingPass;
import util.AppException;
import util.DateTimeUtil;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.LocalDateTime;

import static services.PdfTools.*;

/**
 * Boarding pass / e-ticket as a real PDF (Apache PDFBox), built only from the reservation data in the database.
 * Layout: header band, route, flight details, a tear-off stub and the QR code used for verification.
 */
public final class TicketPdfGenerator {

    private static final float W = PDRectangle.A4.getHeight();   // landscape A4
    private static final float H = PDRectangle.A4.getWidth();

    private TicketPdfGenerator() {
    }

    public static byte[] generate(BoardingPass p) {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle(W, H));
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                draw(doc, cs, p);
            }
            doc.getDocumentInformation().setTitle("AeroLine boarding pass " + p.reservationId());
            doc.getDocumentInformation().setAuthor("AeroLine Flight Reservation System");
            return toBytes(doc);
        } catch (IOException e) {
            throw new AppException("The boarding pass PDF could not be created: " + e.getMessage());
        }
    }

    private static void draw(PDDocument doc, PDPageContentStream cs, BoardingPass p) throws IOException {
        float left = 40, top = H - 60, cardW = W - 80, cardH = 360, stubX = left + cardW - 220;
        float bottom = top - cardH;
        rect(cs, new Color(0xF4, 0xF7, 0xFC), 0, 0, W, H);
        rect(cs, Color.WHITE, left, bottom, cardW, cardH);
        rect(cs, NAVY, left, top - 56, cardW, 56);
        text(cs, BOLD, 22, Color.WHITE, left + 20, top - 36, "AeroLine");
        text(cs, REGULAR, 11, new Color(0xC9, 0xD6, 0xEA), left + 130, top - 35, "BOARDING PASS  |  E-TICKET");
        text(cs, BOLD, 12, Color.WHITE, stubX + 16, top - 35, p.airline());

        // route
        float y = top - 110;
        text(cs, BOLD, 40, TEXT, left + 24, y, p.from());
        text(cs, BOLD, 26, BLUE, left + 150, y + 6, ">");
        text(cs, BOLD, 40, TEXT, left + 200, y, p.to());
        text(cs, REGULAR, 11, MUTED, left + 24, y - 20, p.fromCity());
        text(cs, REGULAR, 11, MUTED, left + 200, y - 20, p.toCity());

        // details grid
        String[][] fields = {
                {"PASSENGER", p.travelerName()}, {"PASSPORT", mask(p.passport())}, {"RESERVATION", p.reservationId()},
                {"FLIGHT", p.flightNumber()}, {"DATE", DateTimeUtil.date(p.departure())},
                {"SEAT / CLASS", p.seat() + "  " + p.seatClass()},
                {"DEPARTURE", DateTimeUtil.time(p.departure())}, {"ARRIVAL", DateTimeUtil.dateTime(p.arrival())},
                {"BOARDING", DateTimeUtil.time(p.boardingTime())}};
        float gx = left + 24, gy = y - 64, colW = (stubX - left - 48) / 3f;
        for (int i = 0; i < fields.length; i++) {
            float x = gx + (i % 3) * colW;
            float fy = gy - (i / 3) * 48;
            text(cs, REGULAR, 8, MUTED, x, fy, fields[i][0]);
            text(cs, BOLD, 13, TEXT, x, fy - 16, fit(BOLD, 13, fields[i][1], colW - 10));
        }
        text(cs, REGULAR, 8, MUTED, gx, bottom + 52, "GATE");
        text(cs, BOLD, 13, TEXT, gx, bottom + 36, p.gate());
        text(cs, REGULAR, 8, MUTED, gx + 60, bottom + 38,
                "Gate assigned by AeroLine, not by the airline. Check the airport screens; it may change.");
        text(cs, REGULAR, 8, MUTED, gx, bottom + 16, "Boarding closes 15 minutes before departure. Bring the "
                + "passport shown on this pass.");

        // tear-off stub
        cs.setStrokingColor(new Color(0xCB, 0xD5, 0xE1));
        cs.setLineDashPattern(new float[]{4, 4}, 0);
        cs.moveTo(stubX, bottom + 10);
        cs.lineTo(stubX, top - 66);
        cs.stroke();
        cs.setLineDashPattern(new float[]{}, 0);
        float sx = stubX + 16;
        text(cs, BOLD, 16, TEXT, sx, top - 92, p.from() + "  >  " + p.to());
        text(cs, REGULAR, 9, MUTED, sx, top - 110, p.flightNumber() + "  |  Seat " + p.seat());
        text(cs, REGULAR, 9, MUTED, sx, top - 124, fit(REGULAR, 9, p.travelerName(), 190));

        BufferedImage qr = QrCodeGenerator.isAvailable() ? QrCodeGenerator.generate(p.qrText(), 300) : null;
        if (qr != null) {
            PDImageXObject image = LosslessFactory.createFromImage(doc, qr);
            cs.drawImage(image, sx, bottom + 60, 170, 170);
        } else {
            text(cs, REGULAR, 8, MUTED, sx, bottom + 140, "QR code unavailable (ZXing library missing).");
        }
        text(cs, REGULAR, 7, MUTED, sx, bottom + 46, fit(REGULAR, 7, "Verify: " + p.qrText(), 190));
        text(cs, REGULAR, 7, MUTED, sx, bottom + 34, "Issued " + DateTimeUtil.dateTime(LocalDateTime.now()));
    }

    /** Only the first two and last three characters of the passport are printed. */
    private static String mask(String passport) {
        if (passport == null || passport.length() < 6) {
            return passport == null ? "" : passport;
        }
        return passport.substring(0, 2) + "*".repeat(passport.length() - 5) + passport.substring(passport.length() - 3);
    }
}
