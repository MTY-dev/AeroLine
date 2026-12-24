package ui;

import controller.AuthController;
import controller.ReservationController;
import javafx.application.Platform;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import model.Flight;
import model.FlightDetails;
import model.Passenger;
import model.Reservation;
import model.Seat;
import model.enums.ChangeType;
import model.enums.ExportFormat;
import model.enums.ReportType;
import model.enums.SeatClass;
import model.enums.UserRole;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import persistence.DataBaseConnection;
import persistence.FlightPersistenceHandler;
import ui.admin.UserManagementUI;
import ui.components.Ui;
import ui.manager.FlightManagementUI;
import ui.manager.ReportUI;
import ui.passenger.CompareFlightUI;
import ui.passenger.FlightStatusUI;
import ui.passenger.PaymentUI;
import ui.passenger.PromoCodeUI;
import ui.passenger.ReservationUI;
import ui.passenger.ReservationViewUI;
import ui.passenger.SearchFlightUI;
import util.Session;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Drives the JavaFX screens like a user: every SSD event of SD1-SD12 is sent to the screen class of the SD's UI
 * lifeline, the screen calls its controller, and the result is checked in the database. Each screen is saved as a
 * PNG in target/ui-screenshots. Needs a display (xvfb-run on Linux) and the database used by SequenceDiagramIT.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class UiFlowIT {

    private static final File SHOTS = new File("target/ui-screenshots");
    private static final List<String> messages = new ArrayList<>();
    private static Stage stage;

    @BeforeAll
    static void startJavaFx() throws Exception {
        SHOTS.mkdirs();
        persistence.WalletPersistenceHandler wallets = new persistence.WalletPersistenceHandler();
        DataBaseConnection.getInstance().inTransaction(() -> {
            model.Wallet w = wallets.findByUserId("PAS-000027");
            w.changePin(util.PasswordHasher.hash("1234"));
            wallets.update(w);
            wallets.updateBalance(w.getWalletId(), 900_000);
            return null;
        });
        CountDownLatch started = new CountDownLatch(1);
        Platform.startup(started::countDown);
        started.await(10, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
        fx(() -> {
            stage = new Stage();
            stage.setWidth(1280);
            stage.setHeight(860);
            AeroLineApp.useStage(stage);
            AeroLineApp.showLogin();
            stage.show();
            return null;
        });
        Ui.recordMessages(messages, "1234");
        shot("00-login");
    }

    @AfterAll
    static void stop() throws Exception {
        fx(() -> {
            stage.close();
            return null;
        });
        Ui.recordMessages(null, null);
    }

    @BeforeEach
    void clearMessages() {
        messages.clear();
    }

    // ---------- helpers ----------

    private static <T> T fx(Supplier<T> work) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                result.set(work.get());
            } catch (Throwable t) {
                error.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS), "JavaFX step timed out");
        if (error.get() != null) {
            throw new AssertionError(error.get());
        }
        return result.get();
    }

    private static void shot(String name) throws Exception {
        Thread.sleep(400);   // let JavaFX lay the page out
        WritableImage img = fx(() -> stage.getScene().snapshot(null));
        BufferedImage out = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        PixelReader pr = img.getPixelReader();
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                out.setRGB(x, y, pr.getArgb(x, y));
            }
        }
        ImageIO.write(out, "png", new File(SHOTS, name + ".png"));
    }

    private static String sql(String query, Object... params) throws Exception {
        try (ResultSet rs = DataBaseConnection.getInstance().executeQuery(query, params)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static void login(String login, String password) throws Exception {
        fx(() -> {
            Session.logout();
            new AuthController().login(login, password);
            AeroLineApp.showMain();
            return null;
        });
    }

    private static void noErrors() {
        assertTrue(messages.stream().noneMatch(m -> m.startsWith("ERROR")), "unexpected error: " + messages);
    }

    private static Flight bookableFlight() {
        return new FlightPersistenceHandler().findAll().stream()
                .filter(f -> f.isBookable() && f.getTotalSeats() >= 60 && f.getAvailableSeatCount() > 20
                        && f.getDepartureDateTime().isAfter(LocalDateTime.now().plusDays(4)))
                .findFirst().orElseThrow();
    }

    // ---------- passenger: SD1, SD2, SD3, SD6, SD7, SD10, SD4, SD5, SD11 ----------

    @Test
    @Order(1)
    void passengerSearchCompareBookPayModifyCancelTrack() throws Exception {
        login(sql("SELECT email FROM users WHERE user_id = 'PAS-000027'"), "Pas123.");
        Flight f = bookableFlight();
        String from = f.getDepartureAirport().getAirportCode();
        String to = f.getArrivalAirport().getAirportCode();
        LocalDate day = f.getDepartureDateTime().toLocalDate();

        // SD1
        SearchFlightUI search = fx(() -> {
            SearchFlightUI s = new SearchFlightUI();
            MainView.show(s.getView());
            s.searchFlight(from, to, day);
            return s;
        });
        shot("01-sd1-search-results");
        noErrors();
        fx(() -> {
            search.searchFlight(from, from, day);
            return null;
        });
        shot("02-sd1-invalid-criteria");

        // SD2
        List<Integer> ids = new FlightPersistenceHandler().findAll().stream()
                .filter(x -> x.isBookable() && x.getDepartureDateTime().isAfter(LocalDateTime.now().plusDays(2)))
                .limit(3).map(Flight::getFlightId).toList();
        fx(() -> {
            MainView.show(new CompareFlightUI(ids).getView());
            return null;
        });
        shot("03-sd2-compare");
        noErrors();

        // SD3
        ReservationUI booking = fx(() -> ReservationUI.bookFlight(f));
        shot("04-sd3-seat-map");
        String seatNumber = new ReservationController().getAvailableSeats(f).stream()
                .filter(s -> s.getSeatClass() == SeatClass.ECONOMY && !s.isExtraLegroom()).findFirst()
                .orElseThrow().getSeatNumber();
        fx(() -> {
            booking.selectSeat(seatNumber);
            return null;
        });
        shot("05-sd3-reservation-summary");
        fx(() -> {
            booking.confirmReservation(null);
            return null;
        });
        shot("06-sd3-pending-reservation");
        noErrors();
        String reservationId = sql("SELECT reservation_id FROM reservations WHERE passenger_id = 'PAS-000027' "
                + "AND flight_id = ? AND status = 'PENDING'", f.getFlightId());
        assertNotNull(reservationId, "SSD confirmReservation -> makeReservation saved a Pending reservation");
        Reservation pending = fx(() -> new ReservationController().getReservationDetails(reservationId));

        // SD6
        fx(() -> {
            PromoCodeUI promo = new PromoCodeUI(pending);
            promo.requestCode();
            promo.enterCode("FLAT2000");
            promo.confirmPromoCode();
            return null;
        });
        assertTrue(messages.stream().anyMatch(m -> m.contains("Promo code applied")), messages.toString());
        assertEquals("FLAT2000", sql("SELECT promo_code FROM reservations WHERE reservation_id = ?", reservationId));

        // SD7
        fx(() -> {
            PaymentUI payment = new PaymentUI(pending);
            payment.selectMakePayment();
            payment.confirmPayment();
            return null;
        });
        assertTrue(messages.stream().anyMatch(m -> m.contains("Payment successful")), messages.toString());
        assertEquals("CONFIRMED", sql("SELECT status FROM reservations WHERE reservation_id = ?", reservationId));

        // SD10
        fx(() -> {
            ReservationViewUI view = new ReservationViewUI();
            MainView.show(view.getView());
            view.selectReservation(reservationId);
            return null;
        });
        shot("07-sd10-reservation-details");
        noErrors();

        // SD4
        Reservation paid = fx(() -> new ReservationController().getReservationDetails(reservationId));
        Seat business = fx(() -> new ReservationController().getChangeOptions(paid, ChangeType.SEAT)).seats().stream()
                .filter(s -> s.getSeatClass() == SeatClass.BUSINESS).findFirst().orElseThrow();
        fx(() -> {
            ReservationUI modify = ReservationUI.openFor(paid, true);
            modify.selectModification(ChangeType.SEAT);
            return null;
        });
        shot("08-sd4-modify-options");
        fx(() -> {
            ReservationUI modify = ReservationUI.openFor(paid, true);
            modify.selectModification(ChangeType.SEAT);
            modify.selectNewFlight(business);
            return null;
        });
        shot("09-sd4-modified");
        noErrors();
        assertEquals("MODIFIED", sql("SELECT status FROM reservations WHERE reservation_id = ?", reservationId));

        // SD5
        Reservation modified = fx(() -> new ReservationController().getReservationDetails(reservationId));
        fx(() -> ReservationUI.openFor(modified, false));
        shot("10-sd5-cancellation-details");
        fx(() -> {
            ReservationUI.openFor(modified, false).confirmCancellation();
            return null;
        });
        shot("11-sd5-cancelled");
        noErrors();
        assertEquals("CANCELLED", sql("SELECT status FROM reservations WHERE reservation_id = ?", reservationId));

        // SD11
        fx(() -> {
            FlightStatusUI status = new FlightStatusUI();
            MainView.show(status.getView());
            status.enterFlightNumber(f.getFlightNumber(), day);
            return null;
        });
        shot("12-sd11-flight-status");
        noErrors();

        for (String key : List.of("dashboard", "wallet", "waitlist", "notifications", "complaints", "profile")) {
            fx(() -> {
                MainView.select(key);
                return null;
            });
            shot("13-passenger-" + key);
        }
        noErrors();
    }

    // ---------- admin: SD8 ----------

    @Test
    @Order(2)
    void adminManagesUsers() throws Exception {
        login("Admin", "Admin123.");
        shot("20-sd8-manage-users");
        UserManagementUI users = fx(() -> {
            UserManagementUI u = new UserManagementUI();
            MainView.show(u.getView());
            u.enterUserDetails("Ui Test", "ui.test@example.com", "03215550000", UserRole.PASSENGER,
                    new model.AccountData(null, null, null, LocalDate.of(1998, 3, 3), "UI1234567", "33333-4444444-5",
                            null, null, null), "Passw0rd1", "1234");
            return u;
        });
        assertTrue(messages.stream().anyMatch(m -> m.contains("User created")), messages.toString());
        assertNotNull(sql("SELECT user_id FROM users WHERE email = 'ui.test@example.com'"));
        messages.clear();
        fx(() -> users.enterUserDetails("Dup", "ui.test@example.com", "03215550001", UserRole.PASSENGER,
                new model.AccountData(null, null, null, LocalDate.of(1998, 3, 3), "UI1234568", "33333-4444444-6",
                        null, null, null), "Passw0rd1", "1234"));
        assertTrue(messages.stream().anyMatch(m -> m.startsWith("ERROR") && m.contains("already exists")),
                "3.1.7 displayError(reason): " + messages);
        for (String key : List.of("dashboard", "accounts", "flights", "flat", "promos", "complaints")) {
            fx(() -> {
                MainView.select(key);
                return null;
            });
            shot("21-admin-" + key);
        }
    }

    // ---------- manager: SD9, SD12 ----------

    @Test
    @Order(3)
    void managerCreatesFlightAndGeneratesReport() throws Exception {
        login("amoeed@pk.com", "Manager123.");
        shot("30-sd9-manage-flights");
        LocalDateTime dep = LocalDateTime.now().plusDays(15).withHour(8).withMinute(30).withSecond(0).withNano(0);
        fx(() -> {
            FlightManagementUI ui = new FlightManagementUI();
            MainView.show(ui.getView());
            ui.enterFlightDetails(new FlightDetails("ISB", "LHE", dep, dep.plusMinutes(55), 14000, 60));
            ui.refresh();
            return null;
        });
        assertTrue(messages.stream().anyMatch(m -> m.contains("Flight created")), messages.toString());
        shot("31-sd9-flight-created");

        File pdf = new File(SHOTS, "occupancy-report.pdf");
        fx(() -> {
            ReportUI reports = new ReportUI();
            MainView.show(reports.getView());
            reports.selectReportType(ReportType.OCCUPANCY);
            reports.enterReportCriteria(LocalDate.now().minusDays(10), LocalDate.now().plusDays(30));
            reports.exportTo(ExportFormat.PDF, pdf);
            return null;
        });
        shot("32-sd12-report");
        assertTrue(messages.stream().anyMatch(m -> m.contains("Report exported")), messages.toString());
        assertTrue(pdf.length() > 500, "PDF exported");
        for (String key : List.of("dashboard", "disruption", "complaints")) {
            fx(() -> {
                MainView.select(key);
                return null;
            });
            shot("33-manager-" + key);
        }
        noErrors();
    }

    @Test
    @Order(4)
    void roleMenusOnlyShowAllowedScreens() throws Exception {
        login("Admin", "Admin123.");
        assertNull(Ui.call(() -> new ReservationController().viewReservations((Passenger) null)));
        assertTrue(messages.stream().anyMatch(m -> m.contains("not allowed")), "Admin cannot use booking screens");
    }
}
