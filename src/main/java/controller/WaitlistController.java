package controller;

import model.Flight;
import model.Passenger;
import model.Reservation;
import model.Seat;
import model.Transaction;
import model.User;
import model.WaitlistEntry;
import model.Wallet;
import model.enums.SeatStatus;
import model.enums.UserRole;
import model.enums.WaitlistStatus;
import persistence.DataBaseConnection;
import persistence.FlightPersistenceHandler;
import persistence.ReservationPersistenceHandler;
import persistence.SeatPersistenceHandler;
import persistence.TransactionPersistenceHandler;
import persistence.UserPersistenceHandler;
import persistence.WaitlistPersistenceHandler;
import persistence.WalletPersistenceHandler;
import services.NotificationService;
import util.AppException;
import util.IDGenerator;
import util.Money;
import util.Session;

import java.sql.Savepoint;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Join Waitlist (passenger) and the automatic booking when a seat is released (not in the sequence diagrams).
 * The booking reuses the SD3/SD7 domain steps: Passenger.createReservation, Wallet.deduct, Reservation.confirm.
 */
public class WaitlistController {

    public record WaitlistInfo(Flight flight, double fare, double walletBalance, int queueSize) {
    }

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final FlightPersistenceHandler flightPersistence = new FlightPersistenceHandler();
    private final SeatPersistenceHandler seatPersistence = new SeatPersistenceHandler();
    private final ReservationPersistenceHandler reservationPersistence = new ReservationPersistenceHandler();
    private final UserPersistenceHandler userPersistence = new UserPersistenceHandler();
    private final WalletPersistenceHandler walletPersistence = new WalletPersistenceHandler();
    private final TransactionPersistenceHandler transactionPersistence = new TransactionPersistenceHandler();
    private final WaitlistPersistenceHandler entries = new WaitlistPersistenceHandler();
    private final NotificationService notifier = new NotificationService();

    /** Flight, fare, wallet balance and queue size shown before joining. */
    public WaitlistInfo getJoinInfo(Flight flight) {
        User me = Session.requireRole(UserRole.PASSENGER);
        Flight f = flightPersistence.findById(flight.getFlightId());
        Wallet w = walletPersistence.findByUserId(me.getUserId());
        if (f == null || w == null) {
            throw new AppException("Flight or wallet not found.");
        }
        return new WaitlistInfo(f, f.getDiscountedFare(), w.getBalance(), entries.countActive(f.getFlightId()));
    }

    public WaitlistEntry joinWaitlist(Flight flight) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return db.inTransaction(() -> {
            Flight f = flightPersistence.findByIdForUpdate(flight.getFlightId());
            if (f == null) {
                throw new AppException("Flight not found.");
            }
            if (!f.isOpenForSale()) {
                throw new AppException("The waitlist is closed: this flight is cancelled or has departed.");
            }
            if (!f.isFull()) {
                throw new AppException("This flight has available seats. Please reserve a seat instead.");
            }
            if (!f.isWaitlistOpen()) {
                throw new AppException("The waitlist closes " + Flight.WAITLIST_CLOSE_HOURS + " hours before departure.");
            }
            boolean hasReservation = reservationPersistence.findByPassenger(me.getUserId()).stream()
                    .anyMatch(r -> r.getFlight().getFlightId() == f.getFlightId() && r.isActive());
            if (hasReservation) {
                throw new AppException("You already have a reservation on this flight.");
            }
            if (entries.existsActive(me.getUserId(), f.getFlightId())) {
                throw new AppException("You are already on the waitlist for this flight.");
            }
            Wallet wallet = walletPersistence.findByUserId(me.getUserId());
            double fare = f.getDiscountedFare();
            if (!wallet.hasSufficientBalance(fare)) {
                throw new AppException("Your wallet balance (" + Money.format(wallet.getBalance())
                        + ") is lower than the fare (" + Money.format(fare)
                        + "). Top up your wallet to join the waitlist.");
            }
            String id = IDGenerator.nextWaitlistId();
            int position = entries.countActive(f.getFlightId()) + 1;
            entries.save(new WaitlistEntry(id, me.getUserId(), f.getFlightId(), null, position,
                    WaitlistStatus.ACTIVE, null, null, null));
            notifier.notifyUser(me.getUserId(), "Joined waitlist", "You are number " + position
                    + " on the waitlist for " + f.getFlightNumber() + ". A seat is booked and paid from your wallet "
                    + "automatically when one is free.", "WAITLIST", id);
            return entries.findById(id);
        });
    }

    public List<WaitlistEntry> getMyEntries() {
        User me = Session.requireRole(UserRole.PASSENGER);
        return entries.findByPassenger(me.getUserId());
    }

    /** Current place in the queue (1 = next). */
    public int getPosition(WaitlistEntry entry) {
        Session.requireRole(UserRole.PASSENGER);
        return entries.getPosition(entry);
    }

    public void leaveWaitlist(WaitlistEntry entry) {
        User me = Session.requireRole(UserRole.PASSENGER);
        db.inTransaction(() -> {
            WaitlistEntry e = entries.findById(entry.waitlistId());
            if (e == null) {
                throw new AppException("Entry not found.");
            }
            if (!e.passengerId().equals(me.getUserId())) {
                throw new SecurityException("You can only change your own waitlist entries.");
            }
            if (e.status() != WaitlistStatus.ACTIVE) {
                throw new AppException("This waitlist entry is no longer active.");
            }
            entries.update(e.cancel());
            return null;
        });
    }

    /**
     * Called inside the caller's transaction right after a seat became Available.
     * Books the first Active entry; skips entries whose wallet is too low.
     */
    void processWaitlist(int flightId, int seatId) {
        Flight flight = flightPersistence.findById(flightId);
        if (flight == null || !flight.isOpenForSale()
                || LocalDateTime.now().isAfter(flight.getDepartureDateTime().minusHours(Flight.WAITLIST_CLOSE_HOURS))) {
            return;
        }
        Seat seat = seatPersistence.findByIdForUpdate(seatId);
        if (seat == null || seat.getStatus() != SeatStatus.AVAILABLE) {
            return;
        }
        while (true) {
            WaitlistEntry next = entries.getNextActive(flightId);
            if (next == null) {
                return;    // nobody waiting: the seat stays Available
            }
            if (tryBook(next, flight, seat)) {
                return;
            }
        }
    }

    /** Flight cancelled or departed: every Active entry expires and the passengers are told. */
    void expireWaitlist(int flightId) {
        for (WaitlistEntry e : entries.findActiveByFlight(flightId)) {
            notifier.notifyUser(e.passengerId(), "Waitlist closed", "The waitlist for flight " + e.flightNumber()
                    + " has closed because the flight is cancelled or has departed.", "WAITLIST", e.waitlistId());
        }
        entries.expireAll(flightId);
    }

    /** True when the entry got the seat; false when it was skipped or cancelled and the next entry should be tried. */
    private boolean tryBook(WaitlistEntry entry, Flight flight, Seat seat) {
        if (!(userPersistence.findById(entry.passengerId()) instanceof Passenger passenger) || !passenger.isActive()) {
            entries.update(entry.cancel());
            return false;
        }
        if (reservationPersistence.travelerHasActive(flight.getFlightId(), passenger.getPassportNumber())) {
            entries.update(entry.cancel());
            notifier.notifyPassenger(passenger, "Waitlist entry cancelled", "You already hold a reservation on "
                    + flight.getFlightNumber() + ", so your waitlist entry was cancelled.", "WAITLIST", entry.waitlistId());
            return false;
        }
        Wallet wallet = walletPersistence.findByUserIdForUpdate(passenger.getUserId());
        Savepoint savepoint = db.setSavepoint();
        try {
            Reservation r = passenger.createReservation(flight, seat);
            double amount = r.calculateFinalAmount();
            if (wallet == null || !wallet.hasSufficientBalance(amount)) {
                db.rollbackTo(savepoint);
                seat.release();
                skip(entry, passenger, flight, amount);
                return false;
            }
            reservationPersistence.save(r);
            seatPersistence.updateStatus(seat.getSeatId(), seat.getStatus());
            Transaction t = wallet.deduct(amount, r, "Waitlist auto-booking " + r.getReservationId());
            walletPersistence.updateBalance(wallet.getWalletId(), wallet.getBalance());
            transactionPersistence.save(t);
            r.confirm();
            reservationPersistence.update(r);
            entries.update(entry.markBooked(r.getReservationId()));
            flightPersistence.refreshAvailableSeats(flight.getFlightId());
            notifier.notifyPassenger(passenger, "Waitlist booking confirmed", "A seat is free! Reservation "
                    + r.getReservationId() + " on " + flight.getFlightNumber() + ", seat " + seat.getSeatNumber()
                    + ", fare " + Money.format(amount) + " was paid from your wallet.", "WAITLIST", r.getReservationId());
            db.releaseSavepoint(savepoint);
            return true;
        } catch (RuntimeException e) {
            db.rollbackTo(savepoint);
            seat.release();
            System.err.println("Waitlist auto-booking failed for " + entry.waitlistId() + ": " + e.getMessage());
            skip(entry, passenger, flight, flight.getDiscountedFare());
            return false;
        }
    }

    private void skip(WaitlistEntry entry, Passenger passenger, Flight flight, double fare) {
        entries.update(entry.markSkipped());
        notifier.notifyPassenger(passenger, "Waitlist booking skipped", "A seat on " + flight.getFlightNumber()
                + " became free, but your wallet could not cover " + Money.format(fare)
                + ". You lost your place. Top up your wallet and join the waitlist again if seats are still full.",
                "WAITLIST", entry.waitlistId());
    }
}
