package model;

import model.enums.AccountStatus;
import model.enums.ChangeType;
import model.enums.DiscountType;
import model.enums.FlightStatus;
import model.enums.ReservationStatus;
import model.enums.SeatClass;
import model.enums.SeatStatus;
import model.enums.TransactionType;
import org.junit.jupiter.api.Test;
import util.PasswordHasher;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** Business rules of the domain classes, without a database. */
class DomainModelTest {

    private static final Airline PK = new Airline(1, "PIA", "PK");
    private static final Airport ISB = new Airport("ISB", "Islamabad Intl", "Islamabad", "Pakistan");
    private static final Airport KHI = new Airport("KHI", "Jinnah Intl", "Karachi", "Pakistan");

    private Flight flight(int seats, double fare, int daysAhead) {
        LocalDateTime dep = LocalDateTime.now().plusDays(daysAhead);
        Flight f = new Flight("PK999", PK, ISB, KHI, dep, dep.plusHours(2), fare, seats, FlightStatus.SCHEDULED);
        f.setAvailableSeats(seats);
        return f;
    }

    private Passenger passenger() {
        return new Passenger("PAS-1", "Ali Khan", "ali@example.com", "03001234567", PasswordHasher.hash("Secret123"),
                AccountStatus.ACTIVE, "AB1234567", "12345-1234567-1", LocalDate.of(2000, 1, 1));
    }

    @Test
    void flightCreatesItsSeatsWithCabinLayout() {
        Flight f = flight(60, 20000, 5);
        assertEquals(60, f.getSeats().size());
        assertEquals(SeatClass.BUSINESS, f.findSeat("1A").getSeatClass());
        assertEquals(15000, f.findSeat("2C").getSurcharge());
        assertEquals(SeatClass.ECONOMY, f.findSeat("4A").getSeatClass());
        assertTrue(f.findSeat("10B").isExtraLegroom());
        assertNull(f.findSeat("99Z"));
        assertEquals(60, f.getAvailableSeats().size());
    }

    @Test
    void flightStatusChangesFollowTheAllowedMoves() {
        Flight f = flight(6, 10000, 5);
        FlightHistory log = f.changeStatus(FlightStatus.DELAYED);
        assertEquals(FlightStatus.SCHEDULED, log.getOldStatus());
        assertEquals(FlightStatus.DELAYED, log.getNewStatus());
        assertThrows(IllegalStateException.class, () -> f.changeStatus(FlightStatus.ARRIVED));
        f.changeStatus(FlightStatus.DEPARTED);
        f.changeStatus(FlightStatus.ARRIVED);
        assertThrows(IllegalStateException.class, () -> f.changeStatus(FlightStatus.SCHEDULED));
    }

    @Test
    void rescheduleKeepsStatusAndRejectsBadTimes() {
        Flight f = flight(6, 10000, 5);
        LocalDateTime dep = LocalDateTime.now().plusDays(6);
        FlightHistory log = f.reschedule(dep, dep.plusHours(3));
        assertTrue(log.isReschedule());
        assertEquals(dep, f.getDepartureDateTime());
        assertThrows(IllegalArgumentException.class, () -> f.reschedule(dep, dep.minusHours(1)));
    }

    @Test
    void bookableNeedsOpenFlightAndFreeSeats() {
        Flight f = flight(6, 10000, 5);
        assertTrue(f.isBookable());
        f.setAvailableSeats(0);
        assertFalse(f.isBookable());
        assertTrue(f.isWaitlistOpen());
        Flight past = flight(6, 10000, -1);
        assertFalse(past.isBookable());
    }

    @Test
    void passengerCreatesPendingReservationAndReservesSeat() {
        Passenger p = passenger();
        Flight f = flight(60, 20000, 5);
        Seat s = f.findSeat("5A");
        Reservation r = p.createReservation(f, s);
        assertEquals(ReservationStatus.PENDING, r.getStatus());
        assertEquals(SeatStatus.BOOKED, s.getStatus());
        assertEquals(20000, r.calculateFinalAmount());
        assertNotNull(r.getPaymentDeadline());
        assertTrue(p.hasActiveReservationOn(f));
        assertFalse(r.isPaymentExpired());
    }

    @Test
    void reservationFareIncludesSurchargeAndFlatDiscount() {
        LocalDateTime dep = LocalDateTime.now().plusDays(5);
        Flight f = new Flight(1, "PK1", PK, ISB, KHI, dep, dep.plusHours(2), 10000, 60, 60, FlightStatus.SCHEDULED,
                null, 10);
        f.setSeats(new Flight("PK1", PK, ISB, KHI, dep, dep.plusHours(2), 10000, 60, FlightStatus.SCHEDULED).getSeats());
        Reservation r = passenger().createReservation(f, f.findSeat("1A"));
        assertEquals(25000, r.getFare());
        assertEquals(2500, r.getDiscountAmount());
        assertEquals(22500, r.getFinalAmount());
    }

    @Test
    void promoCodeUsesItsStrategyAndOnlyBetterDiscountApplies() {
        PromoCode fixed = new PromoCode("FLAT", DiscountType.FIXED, 2000, LocalDate.now().minusDays(1),
                LocalDate.now().plusDays(5), 10, 0, true);
        PromoCode pct = new PromoCode("PCT", DiscountType.PERCENTAGE, 10, LocalDate.now(), LocalDate.now(), 1, 1, true);
        assertInstanceOf(FixedDiscount.class, fixed.getStrategy());
        assertInstanceOf(PercentageDiscount.class, pct.getStrategy());
        assertEquals(500, pct.calculateDiscount(5000));
        assertEquals(1000, fixed.calculateDiscount(1000), "never more than the fare");
        assertTrue(pct.hasReachedLimit());
        assertThrows(IllegalStateException.class, pct::incrementUsage);

        Flight f = flight(12, 10000, 5);
        Reservation r = passenger().createReservation(f, f.findSeat("2A"));
        assertTrue(fixed.isValid(f, LocalDate.now()));
        assertTrue(r.applyPromo(fixed));
        assertEquals(8000, r.getFinalAmount());
        assertFalse(r.applyPromo(pct), "only one promo code per reservation");
    }

    @Test
    void expiredPromoCodeIsNotValid() {
        PromoCode old = new PromoCode("OLD", DiscountType.FIXED, 100, LocalDate.now().minusDays(10),
                LocalDate.now().minusDays(1), 10, 0, true);
        assertFalse(old.isValid(null, LocalDate.now()));
        PromoCode off = new PromoCode("OFF", DiscountType.FIXED, 100, LocalDate.now(), LocalDate.now(), 10, 0, false);
        assertFalse(off.isValid(null, LocalDate.now()));
    }

    @Test
    void walletCreatesTransactionsAndRejectsOverdraft() {
        Wallet w = new Wallet("PAS-1", 1000, PasswordHasher.hash("1234"));
        Flight f = flight(6, 10000, 5);
        Reservation r = passenger().createReservation(f, f.findSeat("1A"));
        Transaction pay = w.deduct(400, r);
        assertEquals(TransactionType.PAYMENT, pay.getType());
        assertEquals(600, w.getBalance());
        assertEquals(TransactionType.REFUND, w.credit(100, r).getType());
        assertEquals(TransactionType.TOPUP, w.credit(50, null).getType());
        assertEquals(750, w.getBalance());
        assertEquals(3, w.getTransactions().size());
        assertThrows(IllegalStateException.class, () -> w.deduct(10_000, r));
        assertTrue(w.verifyPin("1234"));
        assertFalse(w.verifyPin("0000"));
    }

    @Test
    void confirmOnlyFromPendingAndCancelReleasesSeat() {
        Flight f = flight(12, 10000, 10);
        Seat s = f.findSeat("2A");
        Reservation r = passenger().createReservation(f, s);
        r.confirm();
        assertTrue(r.isPaid());
        assertNull(r.getPaymentDeadline());
        assertThrows(IllegalStateException.class, r::confirm);
        assertTrue(r.isEligibleForCancellation());
        r.cancel();
        assertEquals(ReservationStatus.CANCELLED, r.getStatus());
        assertEquals(1000, r.getCancellationFee(), "10% more than 72 hours before departure");
        assertEquals(SeatStatus.AVAILABLE, s.getStatus());
    }

    @Test
    void changeMovesSeatsAndReturnsTheFareDifference() {
        Flight f = flight(60, 10000, 10);
        Seat economy = f.findSeat("5A");
        Reservation r = passenger().createReservation(f, economy);
        r.confirm();
        assertTrue(r.isEligibleForChange());
        Seat business = f.findSeat("1B");
        assertEquals(15000, r.calculateFareDifference(f, business));
        ReservationChange change = r.change(ChangeType.SEAT, f, business);
        assertEquals(15000, change.getFareDifference());
        assertEquals("5A", change.getOldSeatNumber());
        assertEquals(SeatStatus.AVAILABLE, economy.getStatus());
        assertEquals(SeatStatus.BOOKED, business.getStatus());
        assertEquals(ReservationStatus.MODIFIED, r.getStatus());
        assertEquals(25000, r.getFinalAmount());
    }

    @Test
    void unpaidReservationCannotBeChanged() {
        Flight f = flight(60, 10000, 10);
        Reservation r = passenger().createReservation(f, f.findSeat("5A"));
        assertFalse(r.isEligibleForChange());
        assertThrows(IllegalStateException.class, () -> r.change(ChangeType.SEAT, f, f.findSeat("5B")));
    }

    @Test
    void usersLogInAndAnswerTheirRole() {
        Passenger p = passenger();
        assertTrue(p.login("ALI@example.com", "Secret123"));
        assertFalse(p.login("ali@example.com", "wrong"));
        User admin = new Admin("ADM-1", "admin", PasswordHasher.hash("Admin123."), AccountStatus.ACTIVE);
        assertTrue(admin.login("admin", "Admin123."));
        User manager = new FlightOperationManager("FOM-1", "M", "m@x.com", "0300", "h", AccountStatus.INACTIVE, PK,
                "12345-1234567-1", LocalDate.of(1990, 1, 1));
        assertEquals("PASSENGER", p.getRole());
        assertEquals("ADMIN", admin.getRole());
        assertEquals("MANAGER", manager.getRole());
        assertFalse(manager.isActive());
    }
}
