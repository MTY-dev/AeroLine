package integration;

import controller.AuthController;
import controller.DisruptionController;
import controller.FlightController;
import controller.FlightManagementController;
import controller.PaymentController;
import controller.ReportController;
import controller.ReservationController;
import controller.UserManagementController;
import controller.WaitlistController;
import model.AccountData;
import model.CancellationPolicy;
import model.Flight;
import model.FlightDetails;
import model.FlightHistory;
import model.Passenger;
import model.Report;
import model.Reservation;
import model.ScoredFlight;
import model.Seat;
import model.Transaction;
import model.User;
import model.WaitlistEntry;
import model.Wallet;
import model.enums.ChangeType;
import model.enums.ExportFormat;
import model.enums.FlightStatus;
import model.enums.ReportType;
import model.enums.ReservationStatus;
import model.enums.SeatClass;
import model.enums.SeatStatus;
import model.enums.TransactionType;
import model.enums.UserRole;
import model.enums.WaitlistStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import persistence.DataBaseConnection;
import persistence.PersistenceException;
import persistence.WalletPersistenceHandler;
import services.ReportExporter;
import util.AppException;
import util.PasswordHasher;
import util.Session;

import java.io.File;
import java.nio.file.Files;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Runs SD1-SD12 through the real controllers against AeroLineDB loaded from the project's SQL scripts
 * (Table Creation.sql + Dummy data Inserter.sql). See run-tests.sh.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SequenceDiagramIT {

    private static final String PIN = "1234";
    private static final DataBaseConnection DB = DataBaseConnection.getInstance();

    private final AuthController auth = new AuthController();
    private final FlightController flights = new FlightController();
    private final ReservationController reservations = new ReservationController();
    private final PaymentController payments = new PaymentController();

    @BeforeAll
    static void prepareWallets() {
        WalletPersistenceHandler wallets = new WalletPersistenceHandler();
        DB.inTransaction(() -> {
            for (Wallet w : wallets.findAll()) {
                w.changePin(PasswordHasher.hash(PIN));
                wallets.update(w);
                wallets.updateBalance(w.getWalletId(), 900_000);
            }
            return null;
        });
    }

    @AfterEach
    void logout() {
        Session.logout();
    }

    // ---------- helpers ----------

    private static String sql(String query, Object... params) {
        try (ResultSet rs = DB.executeQuery(query, params)) {
            return rs.next() ? rs.getString(1) : null;
        } catch (java.sql.SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private Passenger loginPassenger(String id) {
        return (Passenger) auth.login(sql("SELECT email FROM users WHERE user_id = ?", id), "Pas123.");
    }

    private double balance(String id) {
        return Double.parseDouble(sql("SELECT balance FROM wallets WHERE wallet_id = ?", id));
    }

    /** A bookable PK flight more than 4 days ahead with business rows (120 seats). */
    private Flight bookableFlight(int skip) {
        return DB.inTransaction(() -> new persistence.FlightPersistenceHandler().findAll()).stream()
                .filter(f -> f.isBookable() && f.getTotalSeats() >= 60 && f.getAvailableSeatCount() > 20
                        && f.getDepartureDateTime().isAfter(LocalDateTime.now().plusDays(4)))
                .skip(skip).findFirst().orElseThrow();
    }

    /** SD3 + SD7 in one step: select, reserve and pay for a seat. */
    private Reservation bookAndPay(Passenger p, Flight f, String seatNumber) {
        Seat s = reservations.selectSeat(f, seatNumber);
        Reservation r = reservations.makeReservation(p, f, s);
        payments.makePayment(r, PIN);
        return reservations.getReservationDetails(r.getReservationId());
    }

    private String freeEconomySeat(Flight f) {
        return reservations.getAvailableSeats(f).stream()
                .filter(s -> s.getSeatClass() == SeatClass.ECONOMY && !s.isExtraLegroom())
                .findFirst().orElseThrow().getSeatNumber();
    }

    // ---------- SD1 ----------

    @Test
    @Order(1)
    void sd1SearchFlight() {
        loginPassenger("PAS-000020");
        Flight f = bookableFlight(0);
        String from = f.getDepartureAirport().getAirportCode();
        String to = f.getArrivalAirport().getAirportCode();
        LocalDate date = f.getDepartureDateTime().toLocalDate();

        List<Flight> found = flights.searchFlights(from, to, date);
        assertTrue(found.stream().anyMatch(x -> x.getFlightId() == f.getFlightId()), "[bookable flights found]");
        assertTrue(found.stream().allMatch(Flight::isBookable), "loop isBookable");
        assertTrue(flights.searchFlights(from, to, date.plusYears(2)).isEmpty(), "[flights not found]");
        assertThrows(IllegalArgumentException.class, () -> flights.searchFlights(from, from, date), "[invalid criteria]");
        assertThrows(IllegalArgumentException.class, () -> flights.searchFlights(from, to, LocalDate.now().minusDays(1)));

        Flight details = flights.getFlightDetails(f.getFlightNumber(), date);
        assertEquals(f.getFlightId(), details.getFlightId(), "3.1.1 findByNumber");
        assertThrows(AppException.class, () -> flights.getFlightDetails("ZZ999", date));
    }

    // ---------- SD2 ----------

    @Test
    @Order(2)
    void sd2CompareFlights() {
        loginPassenger("PAS-000020");
        List<Integer> ids = List.of(bookableFlight(0).getFlightId(), bookableFlight(1).getFlightId());
        assertEquals(2, flights.compareFlights(ids).size());
        List<ScoredFlight> scored = flights.compareFlights(ids, 50, 30, 20);
        assertEquals(1, scored.stream().filter(ScoredFlight::best).count(), "one best-value flight");
        assertThrows(IllegalArgumentException.class, () -> flights.compareFlights(List.of(ids.get(0))),
                "[invalid selection]");
        assertThrows(IllegalArgumentException.class, () -> flights.compareFlights(List.of(1, 2, 3, 4)));
    }

    // ---------- SD3 + SD6 + SD7 ----------

    @Test
    @Order(3)
    void sd3MakeReservation_sd6ApplyPromo_sd7MakePayment() {
        Passenger p = loginPassenger("PAS-000020");
        Flight f = bookableFlight(0);
        int freeBefore = f.getAvailableSeatCount();

        List<Seat> seats = reservations.getAvailableSeats(f);
        assertFalse(seats.isEmpty(), "1.1.3 getAvailableSeats");
        String seatNumber = freeEconomySeat(f);
        Seat seat = reservations.selectSeat(f, seatNumber);
        assertEquals(SeatStatus.HELD, seat.getStatus());
        assertThrows(AppException.class, () -> reservations.selectSeat(f, "99Z"), "seat does not exist");

        Reservation r = reservations.makeReservation(p, f, seat);
        assertEquals(ReservationStatus.PENDING, r.getStatus(), "3.1.1.1 <<create>> Reservation(flight, seat, Pending)");
        assertEquals("BOOKED", sql("SELECT status FROM seats WHERE seat_id = ?", seat.getSeatId()), "3.1.1.2 reserve()");
        assertEquals(freeBefore - 1, Integer.parseInt(sql("SELECT available_seats FROM flights WHERE flight_id = ?",
                f.getFlightId())));
        assertEquals(r.getFinalAmount(), reservations.getPaymentAmount(r), "4.1.1 calculateFinalAmount");
        assertThrows(AppException.class, () -> reservations.selectSeat(f, freeEconomySeat(f)),
                "[duplicate reservation] hasActiveReservationOn");

        // SD6
        assertThrows(AppException.class, () -> reservations.validatePromoCode(r, "NOPE123"), "[promo code not found]");
        AppException expired = assertThrows(AppException.class, () -> reservations.validatePromoCode(r, "WINTER25"));
        assertTrue(expired.getMessage().contains("expired"), "isValid fails for an expired code");
        ReservationController.PromoPreview preview = reservations.validatePromoCode(r, "FLAT2000");
        assertEquals(2000, preview.discount(), 0.01, "FixedDiscount strategy");
        int usedBefore = Integer.parseInt(sql("SELECT times_used FROM promo_codes WHERE code = 'FLAT2000'"));
        assertTrue(reservations.applyPromoCode(r, "FLAT2000"));
        Reservation discounted = reservations.getReservationDetails(r.getReservationId());
        assertEquals(discounted.getFare() - 2000, discounted.getFinalAmount(), 0.01);
        assertEquals(usedBefore + 1, Integer.parseInt(sql("SELECT times_used FROM promo_codes WHERE code = 'FLAT2000'")),
                "3.1.3 incrementUsage");
        assertThrows(AppException.class, () -> reservations.applyPromoCode(r, "SUMMER15"), "one promo per reservation");

        // SD7
        PaymentController.PaymentSummary summary = payments.getPaymentSummary(r);
        assertEquals(discounted.getFinalAmount(), summary.totalAmount(), 0.01);
        assertThrows(AppException.class, () -> payments.makePayment(r, "9999"), "wrong PIN");
        double before = balance(p.getUserId());
        Transaction t = payments.makePayment(r, PIN);
        assertEquals(TransactionType.PAYMENT, t.getType(), "2.1.5.1 <<create>> Transaction(Payment, totalAmount)");
        assertEquals(before - discounted.getFinalAmount(), balance(p.getUserId()), 0.01, "2.1.5 deduct");
        Reservation paid = reservations.getReservationDetails(r.getReservationId());
        assertEquals(ReservationStatus.CONFIRMED, paid.getStatus(), "2.1.7 confirm()");
        assertNull(paid.getPaymentDeadline());
        assertEquals("1", sql("SELECT COUNT(*) FROM transactions WHERE reservation_id = ? AND type = 'PAYMENT'",
                r.getReservationId()));
        assertThrows(AppException.class, () -> payments.makePayment(r, PIN), "already paid");
    }

    @Test
    @Order(4)
    void sd7AlternativePaths() {
        Passenger p = loginPassenger("PAS-000021");
        Flight f = bookableFlight(1);
        Seat s = reservations.selectSeat(f, freeEconomySeat(f));
        Reservation r = reservations.makeReservation(p, f, s);

        DB.executeUpdate("UPDATE wallets SET balance = 10 WHERE wallet_id = ?", p.getUserId());
        AppException low = assertThrows(AppException.class, () -> payments.makePayment(r, PIN));
        assertTrue(low.getMessage().contains("lower than"), "[insufficient balance]");
        DB.executeUpdate("UPDATE wallets SET balance = 900000 WHERE wallet_id = ?", p.getUserId());

        DB.executeUpdate("UPDATE reservations SET payment_deadline = NOW() - INTERVAL 1 MINUTE WHERE reservation_id = ?",
                r.getReservationId());
        AppException expired = assertThrows(AppException.class, () -> payments.makePayment(r, PIN));
        assertTrue(expired.getMessage().contains("time limit"), "[expired payment]");

        Session.logout();
        reservations.releaseExpired();
        assertEquals("CANCELLED", sql("SELECT status FROM reservations WHERE reservation_id = ?", r.getReservationId()),
                "sweeper cancels the unpaid reservation");
        assertEquals("AVAILABLE", sql("SELECT status FROM seats WHERE seat_id = ?", s.getSeatId()), "and frees the seat");
    }

    // ---------- SD4 ----------

    @Test
    @Order(5)
    void sd4ModifyReservation() {
        Passenger p = loginPassenger("PAS-000022");
        Flight f = bookableFlight(2);
        Reservation r = bookAndPay(p, f, freeEconomySeat(f));
        assertTrue(reservations.getModifiableReservations(p).stream()
                .anyMatch(x -> x.getReservationId().equals(r.getReservationId())), "loop isEligibleForChange");

        ReservationController.ChangeOptions options = reservations.getChangeOptions(r, ChangeType.SEAT);
        Seat business = options.seats().stream().filter(s -> s.getSeatClass() == SeatClass.BUSINESS)
                .findFirst().orElseThrow();
        ReservationController.ChangeQuote quote = reservations.checkChange(r, ChangeType.SEAT, f, business);
        assertTrue(quote.difference() > 0, "4.1.3 calculateFareDifference");

        double before = balance(p.getUserId());
        Reservation changed = reservations.modifyReservation(r, ChangeType.SEAT, f, business, PIN);
        assertEquals(ReservationStatus.MODIFIED, changed.getStatus());
        assertEquals(before - quote.difference(), balance(p.getUserId()), 0.01, "5.1.3 deduct(fareDifference)");
        assertEquals("AVAILABLE", sql("SELECT status FROM seats WHERE seat_id = ?", r.getSeat().getSeatId()),
                "5.1.1.1 release() old seat");
        assertEquals("BOOKED", sql("SELECT status FROM seats WHERE seat_id = ?", business.getSeatId()),
                "5.1.1.2 reserve() new seat");
        assertEquals(1, reservations.getChangeHistory(r).size(), "5.1.2 reservationChange saved");

        Seat economy = reservations.getChangeOptions(changed, ChangeType.SEAT).seats().stream()
                .filter(s -> s.getSeatClass() == SeatClass.ECONOMY && !s.isExtraLegroom()).findFirst().orElseThrow();
        double mid = balance(p.getUserId());
        Reservation back = reservations.modifyReservation(changed, ChangeType.SEAT, f, economy, null);
        assertEquals(mid + quote.difference(), balance(p.getUserId()), 0.01, "5.1.4 credit(-fareDifference)");
        assertEquals(2, reservations.getChangeHistory(back).size());

        DB.executeUpdate("UPDATE wallets SET balance = 0 WHERE wallet_id = ?", p.getUserId());
        Seat business2 = reservations.getChangeOptions(back, ChangeType.SEAT).seats().stream()
                .filter(s -> s.getSeatClass() == SeatClass.BUSINESS).findFirst().orElseThrow();
        assertThrows(AppException.class, () -> reservations.checkChange(back, ChangeType.SEAT, f, business2),
                "[balance is not sufficient]");
        DB.executeUpdate("UPDATE wallets SET balance = 900000 WHERE wallet_id = ?", p.getUserId());
    }

    // ---------- SD5 ----------

    @Test
    @Order(6)
    void sd5CancelReservation() {
        Passenger p = loginPassenger("PAS-000023");
        Flight f = bookableFlight(3);
        Reservation r = bookAndPay(p, f, freeEconomySeat(f));
        assertTrue(reservations.getCancellableReservations(p).stream()
                .anyMatch(x -> x.getReservationId().equals(r.getReservationId())), "loop isEligibleForCancellation");

        CancellationPolicy.Quote quote = reservations.getCancellationDetails(r);
        assertTrue(quote.allowed());
        assertEquals(r.getFinalAmount() - quote.fee(), quote.refund(), 0.01, "2.1.2 refundAmount");

        double before = balance(p.getUserId());
        Reservation cancelled = reservations.cancelReservation(r);
        assertEquals(ReservationStatus.CANCELLED, cancelled.getStatus(), "3.1.1 cancel()");
        assertEquals("AVAILABLE", sql("SELECT status FROM seats WHERE seat_id = ?", r.getSeat().getSeatId()),
                "3.1.1.1 release()");
        assertEquals(before + quote.refund(), balance(p.getUserId()), 0.01, "3.1.3 refund -> 3.1.3.1 credit");
        assertEquals("1", sql("SELECT COUNT(*) FROM transactions WHERE reservation_id = ? AND type = 'REFUND'",
                r.getReservationId()));
        assertThrows(AppException.class, () -> reservations.cancelReservation(r), "already cancelled");
    }

    // ---------- SD10 ----------

    @Test
    @Order(7)
    void sd10ViewReservations() {
        Passenger p = loginPassenger("PAS-000020");
        List<Reservation> list = reservations.viewReservations(p);
        assertFalse(list.isEmpty(), "[reservations found]");
        Reservation first = reservations.getReservationDetails(list.get(0).getReservationId());
        assertEquals(p.getUserId(), first.getPassenger().getUserId());
        assertNotNull(first.getFlight().getDepartureAirport().getCity(), "reservation knows its Flight and Airport");

        Session.logout();
        Passenger other = loginPassenger("PAS-000030");
        assertThrows(SecurityException.class, () -> reservations.getReservationDetails(first.getReservationId()),
                "another passenger's reservation");
        assertThrows(SecurityException.class, () -> reservations.viewReservations(p));
        assertNotNull(other);

        // boarding pass PDF: the owner of a paid reservation gets a real PDF, nobody else does
        Session.logout();
        loginPassenger("PAS-000020");
        Reservation paid = reservations.viewReservations(p).stream()
                .filter(r -> r.isPaid() && r.getFlight().isOpenForSale()).findFirst().orElse(null);
        if (paid != null) {
            byte[] pdf = reservations.getBoardingPassPdf(paid);
            try (var doc = org.apache.pdfbox.pdmodel.PDDocument.load(pdf)) {
                String text = new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
                assertTrue(text.contains(paid.getReservationId()), "ticket shows the reservation id");
                assertTrue(text.contains(paid.getFlight().getFlightNumber()), "ticket shows the flight");
            } catch (java.io.IOException e) {
                fail(e);
            }
            Session.logout();
            loginPassenger("PAS-000030");
            assertThrows(SecurityException.class, () -> reservations.getBoardingPassPdf(paid), "not the owner");
        }
        reservations.viewReservations((Passenger) Session.getUser()).stream()
                .filter(r -> !r.isPaid()).findFirst()
                .ifPresent(r -> assertThrows(RuntimeException.class, () -> reservations.getBoardingPassPdf(r),
                        "no boarding pass before payment / after cancellation"));
    }

    // ---------- SD11 ----------

    @Test
    @Order(8)
    void sd11TrackFlightStatus() {
        loginPassenger("PAS-000020");
        Flight f = bookableFlight(0);
        Flight tracked = flights.trackFlightStatus(f.getFlightNumber(), f.getDepartureDateTime().toLocalDate());
        assertEquals(f.getFlightId(), tracked.getFlightId(), "[flight found]");
        assertNull(flights.trackFlightStatus("ZZ999", LocalDate.now()), "[flight not found]");
        assertThrows(IllegalArgumentException.class, () -> flights.trackFlightStatus("hello"), "[invalid input]");
    }

    // ---------- SD8 ----------

    @Test
    @Order(9)
    void sd8ManageUsers() {
        auth.login("Admin", "Admin123.");
        UserManagementController users = new UserManagementController();
        AccountData details = new AccountData(null, null, null, LocalDate.of(1999, 5, 5), "ZX7654321",
                "11111-2222222-3", null, null, null);
        User created = users.addAccount("Test Person", "test.person@example.com", "0301-7654321", UserRole.PASSENGER,
                details, "Passw0rd1", PIN);
        assertNotNull(created.getUserId(), "3.1.5 save(user)");
        assertInstanceOf(Passenger.class, created, "3.1.4 <<create>> User -> Passenger");
        assertEquals("0", sql("SELECT balance FROM wallets WHERE wallet_id = ?", created.getUserId()).replace(".00", ""),
                "passenger gets an empty wallet");

        AppException dup = assertThrows(AppException.class, () -> users.addAccount("Other", "other@example.com",
                "03017654321", UserRole.PASSENGER, new AccountData(null, null, null, LocalDate.of(1999, 5, 5),
                        "ZX7654322", "11111-2222222-4", null, null, null), "Passw0rd1", PIN));
        assertTrue(dup.getMessage().contains("email or phone"), "[duplicate] existsByEmailOrPhone (dashes ignored)");
        assertThrows(IllegalArgumentException.class, () -> users.addAccount("X", "bad-email", "0300", UserRole.PASSENGER,
                details, "Passw0rd1", PIN), "[invalid details] validateDetails");

        int airlineId = Integer.parseInt(sql("SELECT airline_id FROM airlines WHERE code = 'PK'"));
        User manager = users.addAccount("New Manager", "new.manager@example.com", "03009998877", UserRole.MANAGER,
                new AccountData(null, null, null, LocalDate.of(1985, 1, 1), null, "22222-3333333-4", null, null,
                        airlineId), "Passw0rd1", null);
        assertEquals("MANAGER", manager.getRole());
        users.deleteAccount(manager.getUserId());
        assertNull(sql("SELECT user_id FROM users WHERE user_id = ?", manager.getUserId()), "deleteAccount");

        Session.logout();
        loginPassenger("PAS-000020");
        assertThrows(SecurityException.class, () -> users.addAccount("A", "a@b.com", "03001111111",
                UserRole.PASSENGER, details, "Passw0rd1", PIN), "only the Admin manages users");
    }

    // ---------- SD9 + disruption + waitlist ----------

    @Test
    @Order(10)
    void sd9ManageFlights_cancelFlightRefundsAndOffersAlternatives() {
        auth.login("amoeed@pk.com", "Manager123.");
        FlightManagementController fm = new FlightManagementController();
        LocalDateTime dep = LocalDateTime.now().plusDays(9).withHour(10).withMinute(0).withSecond(0).withNano(0);
        Flight a = fm.createFlight(new FlightDetails("ISB", "KHI", dep, dep.plusHours(2), 20000, 12));
        Flight b = fm.createFlight(new FlightDetails("ISB", "KHI", dep.plusHours(5), dep.plusHours(7), 20000, 12));
        assertTrue(a.getFlightNumber().startsWith("PK"));
        assertEquals("12", sql("SELECT COUNT(*) FROM seats WHERE flight_id = ?", a.getFlightId()),
                "loop 3.1.4.1 <<create>> Seat saved with the flight");
        assertEquals("SCHEDULED", sql("SELECT status FROM flights WHERE flight_id = ?", a.getFlightId()));
        assertThrows(IllegalArgumentException.class, () -> fm.createFlight(
                new FlightDetails("ISB", "ISB", dep, dep.plusHours(1), 100, 12)), "[invalid details]");
        Session.logout();

        Passenger paid = loginPassenger("PAS-000024");
        Reservation r1 = bookAndPay(paid, a, "2A");
        Session.logout();
        Passenger unpaid = loginPassenger("PAS-000025");
        Seat s2 = reservations.selectSeat(a, "2B");
        Reservation r2 = reservations.makeReservation(unpaid, a, s2);
        Session.logout();

        auth.login("amoeed@pk.com", "Manager123.");
        fm.rescheduleFlight(fm.getFlight(a.getFlightId()), dep.plusMinutes(30), dep.plusHours(2).plusMinutes(30));
        List<FlightHistory> history = fm.getHistory(a);
        assertTrue(history.stream().anyMatch(FlightHistory::isReschedule), "rescheduleFlight logged");
        fm.cancelFlight(fm.getFlight(a.getFlightId()));
        assertEquals("CANCELLED", sql("SELECT status FROM flights WHERE flight_id = ?", a.getFlightId()));
        assertEquals("CANCELLED", sql("SELECT status FROM reservations WHERE reservation_id = ?", r2.getReservationId()),
                "unpaid reservation cancelled");
        assertEquals("1", sql("SELECT COUNT(*) FROM disruption_offers WHERE reservation_id = ? AND alt_flight_id = ?",
                r1.getReservationId(), b.getFlightId()), "paid reservation gets flight B offered");
        Session.logout();

        loginPassenger("PAS-000024");
        DisruptionController disruption = new DisruptionController();
        var offer = disruption.getOffers(r1).get(0);
        Reservation moved = disruption.acceptOffer(offer.offer());
        assertEquals(b.getFlightId(), moved.getFlight().getFlightId(), "Reservation.change(DISRUPTION)");
        assertEquals(r1.getFinalAmount(), moved.getFinalAmount(), 0.01, "price kept");
        Session.logout();

        auth.login("amoeed@pk.com", "Manager123.");
        double before = balance("PAS-000024");
        fm.cancelFlight(fm.getFlight(b.getFlightId()));
        assertEquals("CANCELLED", sql("SELECT status FROM reservations WHERE reservation_id = ?", r1.getReservationId()));
        assertEquals(before + moved.getFinalAmount(), balance("PAS-000024"), 0.01,
                "no alternative: full refund through PaymentController.refund");
        Session.logout();

        loginPassenger("PAS-000020");
        assertThrows(SecurityException.class, () -> fm.createFlight(new FlightDetails("ISB", "KHI", dep, dep.plusHours(2),
                20000, 12)), "only managers create flights");
    }

    @Test
    @Order(11)
    void waitlistAutoBooksWhenASeatIsFreed() {
        auth.login("amoeed@pk.com", "Manager123.");
        LocalDateTime dep = LocalDateTime.now().plusDays(12).withHour(9).withMinute(0).withSecond(0).withNano(0);
        Flight small = new FlightManagementController().createFlight(
                new FlightDetails("LHE", "KHI", dep, dep.plusHours(2), 15000, 6));
        Session.logout();
        Reservation first = null;
        for (int i = 0; i < 6; i++) {
            String id = String.format("PAS-%06d", 10 + i);
            Passenger p = loginPassenger(id);
            Reservation r = bookAndPay(p, small, (1) + "" + "ABCDEF".charAt(i));
            if (i == 0) {
                first = r;
            }
            Session.logout();
        }
        loginPassenger("PAS-000016");
        WaitlistController waitlist = new WaitlistController();
        WaitlistEntry entry = waitlist.joinWaitlist(flights.getFlight(small.getFlightId()));
        assertEquals(WaitlistStatus.ACTIVE, entry.status());
        Session.logout();

        loginPassenger("PAS-000010");
        reservations.cancelReservation(first);
        Session.logout();
        assertEquals("BOOKED", sql("SELECT status FROM waitlist_entries WHERE waitlist_id = ?", entry.waitlistId()));
        assertEquals("CONFIRMED", sql("SELECT status FROM reservations WHERE passenger_id = 'PAS-000016' AND flight_id = ?",
                small.getFlightId()), "waitlisted passenger booked and paid automatically");
    }

    // ---------- SD12 ----------

    @Test
    @Order(12)
    void sd12GenerateReports() throws Exception {
        auth.login("amoeed@pk.com", "Manager123.");
        ReportController reports = new ReportController();
        Report report = reports.generateReport(ReportType.OCCUPANCY, LocalDate.now().minusDays(30),
                LocalDate.now().plusDays(60));
        assertTrue(report.hasRows(), "[report has rows]");
        assertTrue(report.getReportId() > 0, "saved in the reports table");
        assertFalse(reports.getMyReports().isEmpty(), "findByGeneratedBy");
        assertThrows(IllegalArgumentException.class, () -> reports.generateReport(ReportType.REVENUE, LocalDate.now(),
                LocalDate.now().minusDays(1)), "[invalid criteria]");
        assertFalse(reports.generateReport(ReportType.REVENUE, LocalDate.of(2001, 1, 1), LocalDate.of(2001, 1, 2))
                .hasRows(), "[has no rows]");

        for (ExportFormat format : ExportFormat.values()) {
            File target = File.createTempFile("aeroline-report", "." + format.name().toLowerCase());
            File file = reports.exportReport(report, ReportExporter.create(format, target));
            byte[] bytes = Files.readAllBytes(file.toPath());
            assertTrue(bytes.length > 200, format + " written");
            if (format == ExportFormat.PDF) {
                String text = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
                assertTrue(text.startsWith("%PDF-") && text.trim().endsWith("%%EOF"), "valid PDF structure");
                try (var doc = org.apache.pdfbox.pdmodel.PDDocument.load(bytes)) {
                    String pdfText = new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
                    assertTrue(pdfText.contains("AeroLine") && pdfText.contains("Page 1 of"), "branded, numbered pages");
                }
            }
            assertEquals(format.name(), sql("SELECT export_format FROM reports WHERE report_id = ?", report.getReportId()));
        }
        Session.logout();
        loginPassenger("PAS-000020");
        assertThrows(SecurityException.class, () -> reports.generateReport(ReportType.OCCUPANCY, LocalDate.now(),
                LocalDate.now()), "only managers generate reports");
    }

    // ---------- roles, input, database failure ----------

    @Test
    @Order(13)
    void rolesAndLogin() {
        assertThrows(AppException.class, () -> auth.login("alihaider@gmail.com", "wrong"), "wrong password");
        assertThrows(IllegalArgumentException.class, () -> auth.login("", ""), "empty login");
        auth.login("Admin", "Admin123.");
        assertThrows(SecurityException.class, () -> reservations.getAvailableSeats(bookableFlight(0)),
                "the Admin cannot book");
        Session.logout();
        assertThrows(SecurityException.class, () -> flights.searchFlights("ISB", "KHI", LocalDate.now()),
                "not logged in");
    }

    @Test
    @Order(14)
    void databaseFailureBecomesPersistenceException() {
        PersistenceException e = assertThrows(PersistenceException.class,
                () -> DB.executeQuery("SELECT * FROM no_such_table"));
        assertInstanceOf(java.sql.SQLException.class, e.getCause());
        assertTrue(e.getMessage().startsWith("A database error"));
        assertThrows(PersistenceException.class, () -> DB.inTransaction(() -> {
            DB.executeUpdate("UPDATE wallets SET balance = -5 WHERE wallet_id = 'PAS-000001'");
            return null;
        }), "CHECK (balance >= 0) violation is rolled back");
        assertTrue(balance("PAS-000001") >= 0);
        assertFalse(DB.isInTransaction(), "rollback ends the transaction");
    }
}
