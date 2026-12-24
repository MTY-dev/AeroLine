package controller;

import model.CancellationPolicy;
import model.Flight;
import model.Passenger;
import model.PromoCode;
import model.Reservation;
import model.ReservationChange;
import model.Seat;
import model.TravelerDetails;
import model.User;
import model.Wallet;
import model.Transaction;
import model.enums.ChangeType;
import model.enums.ReservationStatus;
import model.enums.UserRole;
import persistence.DataBaseConnection;
import persistence.FlightPersistenceHandler;
import persistence.PromoCodePersistenceHandler;
import persistence.ReservationChangePersistenceHandler;
import persistence.ReservationPersistenceHandler;
import persistence.SeatPersistenceHandler;
import persistence.TransactionPersistenceHandler;
import persistence.UserPersistenceHandler;
import persistence.WalletPersistenceHandler;
import services.BoardingPassService;
import services.NotificationService;
import services.SeatHoldService;
import util.AppException;
import util.Money;
import util.Session;
import util.Validators;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Class diagram: ReservationController (GRASP Controller). SD3 Make Reservation, SD4 Modify Reservation,
 * SD5 Cancel Reservation, SD6 Apply Promo Code and SD10 View Reservations.
 * Passenger only: any other role gets a SecurityException before anything is read or changed.
 */
public class ReservationController {

    /** SD4 4.1.7 displayFareDifference: what the passenger sees before confirming a change. */
    public record ChangeQuote(String oldFlightNumber, String newFlightNumber, String oldSeat, String newSeat,
                              double oldAmount, double newAmount, double difference, double walletBalance) {
    }

    /** SD4 3.1.3 displayOptions(options): the seats (seat change) or flights (flight change) to choose from. */
    public record ChangeOptions(List<Seat> seats, List<Flight> flights) {
    }

    /** SD6 2.1.11 displayNewTotal(discount, totalAmount). */
    public record PromoPreview(String code, double discount, double newTotal) {
    }

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final FlightPersistenceHandler flightPersistence = new FlightPersistenceHandler();
    private final SeatPersistenceHandler seatPersistence = new SeatPersistenceHandler();
    private final ReservationPersistenceHandler reservationPersistence = new ReservationPersistenceHandler();
    private final ReservationChangePersistenceHandler changePersistence = new ReservationChangePersistenceHandler();
    private final UserPersistenceHandler userPersistence = new UserPersistenceHandler();
    private final WalletPersistenceHandler walletPersistence = new WalletPersistenceHandler();
    private final TransactionPersistenceHandler transactionPersistence = new TransactionPersistenceHandler();
    private final PromoCodePersistenceHandler promoPersistence = new PromoCodePersistenceHandler();
    private final PaymentController paymentController = new PaymentController();
    private final NotificationService notifier = new NotificationService();
    private final BoardingPassService boardingPasses = new BoardingPassService();

    // ---------- SD3 Make Reservation ----------

    /** SD3 1.1 getAvailableSeats(flight): 1.1.1 isBookable, 1.1.3 getAvailableSeats. */
    public List<Seat> getAvailableSeats(Flight flight) {
        Session.requireRole(UserRole.PASSENGER);
        Flight f = loadFlightWithSeats(flight.getFlightId(), false);
        if (!f.isBookable()) {
            throw new AppException("This flight is no longer available for booking.");
        }
        return f.getAvailableSeats();
    }

    /** Every seat of the flight for the seat map (booked and held seats are drawn too). */
    public List<Seat> getSeatMap(Flight flight) {
        Session.requireRole(UserRole.PASSENGER);
        releaseExpired();   // so the map never shows holds that already ran out
        return seatPersistence.findByFlight(flight.getFlightId());
    }

    /**
     * SD3 2.1 selectSeat(flight, seatNumber): 2.1.1 findSeat, 2.1.3 isAvailable,
     * 2.1.5 hasActiveReservationOn(flight). The seat is then held for this passenger for 10 minutes
     * so nobody else takes it while the summary is shown (any earlier hold on the flight is released).
     */
    public Seat selectSeat(Flight flight, String seatNumber) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return db.inTransaction(() -> {
            Passenger passenger = loadPassenger(me);
            Flight f = loadFlightWithSeats(flight.getFlightId(), true);
            if (!f.isOpenForSale()) {
                throw new AppException("This flight is no longer open for booking.");
            }
            Seat seat = f.findSeat(seatNumber);
            if (seat == null) {
                throw new AppException("Seat " + seatNumber + " does not exist on this flight.");
            }
            seat = seatPersistence.findByIdForUpdate(seat.getSeatId());
            if (!seat.isAvailableFor(me.getUserId())) {
                throw new AppException("Seat " + seatNumber + " is not available. Please choose another seat.");
            }
            if (passenger.hasActiveReservationOn(f)) {
                throw new AppException("You already have an active reservation on this flight.");
            }
            releaseOtherHolds(f, me.getUserId(), seat.getSeatId());
            seat.hold(me.getUserId(), SeatHoldService.newExpiry());
            seatPersistence.update(seat);
            flightPersistence.refreshAvailableSeats(f.getFlightId());
            return seat;
        });
    }

    /** The passenger left the seat map: his or her hold is released. */
    public void releaseSeat(Flight flight, Seat seat) {
        User me = Session.requireRole(UserRole.PASSENGER);
        db.inTransaction(() -> {
            Seat s = seatPersistence.findByIdForUpdate(seat.getSeatId());
            if (s != null && s.getFlightId() == flight.getFlightId() && me.getUserId().equals(s.getHeldBy())) {
                s.release();
                seatPersistence.update(s);
                flightPersistence.refreshAvailableSeats(flight.getFlightId());
            }
            return null;
        });
    }

    /** SD3 3.1 makeReservation(currentPassenger, flight, seat) for the passenger himself or herself. */
    public Reservation makeReservation(Passenger p, Flight f, Seat s) {
        return makeReservation(p, f, s, null);
    }

    /**
     * SD3 3.1: 3.1.1 createReservation(flight, seat) on the Passenger, which creates the Pending
     * Reservation (3.1.1.1) and reserves the seat (3.1.1.2). traveler null = the passenger flies.
     */
    public Reservation makeReservation(Passenger p, Flight f, Seat s, TravelerDetails traveler) {
        User me = Session.requireRole(UserRole.PASSENGER);
        if (p == null || !me.getUserId().equals(p.getUserId())) {
            throw new SecurityException("You can only book for your own account.");
        }
        return db.inTransaction(() -> {
            Passenger currentPassenger = loadPassenger(me);
            TravelerDetails t = traveler == null || traveler.self()
                    ? TravelerDetails.forSelf(currentPassenger) : validated(traveler);
            Flight flight = flightPersistence.findByIdForUpdate(f.getFlightId());
            if (flight == null || !flight.isOpenForSale()) {
                throw new AppException("This flight is no longer open for booking.");
            }
            Seat seat = seatPersistence.findByIdForUpdate(s.getSeatId());
            if (seat == null || seat.getFlightId() != flight.getFlightId()) {
                throw new AppException("This seat does not belong to the selected flight.");
            }
            if (!seat.isAvailableFor(me.getUserId())) {
                throw new AppException("Your seat hold has expired or the seat was taken. Please select a seat again.");
            }
            if (t.self() && currentPassenger.hasActiveReservationOn(flight)) {
                throw new AppException("You already have an active reservation on this flight.");
            }
            if (reservationPersistence.travelerHasActive(flight.getFlightId(), t.passport())) {
                throw new AppException("This traveler already has an active reservation on this flight.");
            }
            Reservation reservation = currentPassenger.createReservation(flight, seat, t);
            reservationPersistence.save(reservation);
            seatPersistence.updateStatus(seat.getSeatId(), seat.getStatus());
            flightPersistence.refreshAvailableSeats(flight.getFlightId());
            notifier.notifyPassenger(currentPassenger, "Payment pending", "Reservation "
                    + reservation.getReservationId() + " on " + flight.getFlightNumber()
                    + " is waiting for payment. Pay within " + Reservation.PAYMENT_MINUTES
                    + " minutes or the seat is released.", "BOOKING", reservation.getReservationId());
            return reservation;
        });
    }

    /** SD3 4.1 getPaymentAmount(reservation): 4.1.1 calculateFinalAmount. */
    public double getPaymentAmount(Reservation reservation) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return own(reservation.getReservationId(), me, false).calculateFinalAmount();
    }

    // ---------- SD10 View Reservations ----------

    /** SD10 1.1 viewReservations(passenger): 1.1.1 findByPassenger(userId). */
    public List<Reservation> viewReservations(Passenger passenger) {
        User me = Session.requireRole(UserRole.PASSENGER);
        if (passenger == null || !me.getUserId().equals(passenger.getUserId())) {
            throw new SecurityException("You can only see your own reservations.");
        }
        return reservationPersistence.findByPassenger(me.getUserId());
    }

    /** SD10 2.1 / SD4 2.1 getReservationDetails(reservationId): 2.1.1 findById. */
    public Reservation getReservationDetails(String reservationId) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return own(reservationId, me, false);
    }

    public List<ReservationChange> getChangeHistory(Reservation reservation) {
        User me = Session.requireRole(UserRole.PASSENGER);
        own(reservation.getReservationId(), me, false);
        return changePersistence.findByReservation(reservation.getReservationId());
    }

    public BoardingPassService.BoardingPass getBoardingPass(Reservation reservation) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return boardingPasses.create(own(reservation.getReservationId(), me, false));
    }

    /** The boarding pass as a PDF (only the owner, only paid reservations on a flight that is not cancelled). */
    public byte[] getBoardingPassPdf(Reservation reservation) {
        return services.TicketPdfGenerator.generate(getBoardingPass(reservation));
    }

    // ---------- SD4 Modify Reservation ----------

    /** SD4 1.1 viewReservations + loop 1.1.1 isEligibleForChange. */
    public List<Reservation> getModifiableReservations(Passenger passenger) {
        List<Reservation> eligibleList = new ArrayList<>();
        for (Reservation r : viewReservations(passenger)) {
            if (r.isEligibleForChange()) {
                eligibleList.add(r);
            }
        }
        return eligibleList;
    }

    /**
     * SD4 3.1 getChangeOptions(reservation, changeType). SEAT: 3.1.1 getAvailableSeats of the current flight.
     * FLIGHT: open flights on the same route; the seats of the chosen flight come from getAvailableSeats(flight).
     */
    public ChangeOptions getChangeOptions(Reservation reservation, ChangeType changeType) {
        User me = Session.requireRole(UserRole.PASSENGER);
        Reservation r = own(reservation.getReservationId(), me, false);
        if (!r.isEligibleForChange()) {
            throw new AppException("This reservation can no longer be modified.");
        }
        if (changeType == ChangeType.SEAT) {
            return new ChangeOptions(loadFlightWithSeats(r.getFlight().getFlightId(), false).getAvailableSeats(),
                    List.of());
        }
        if (changeType == ChangeType.FLIGHT) {
            Flight current = r.getFlight();
            return new ChangeOptions(List.of(), flightPersistence.findOpenOnRoute(
                            current.getDepartureAirport().getAirportCode(),
                            current.getArrivalAirport().getAirportCode()).stream()
                    .filter(f -> f.getFlightId() != current.getFlightId() && f.isBookable())
                    .toList());
        }
        throw new IllegalArgumentException("Choose a seat change or a flight change.");
    }

    /**
     * SD4 4.1 checkChange(reservation, changeType, flight, seat): 4.1.1 isAvailable,
     * 4.1.3 calculateFareDifference, 4.1.5 hasSufficientBalance. Nothing is saved.
     */
    public ChangeQuote checkChange(Reservation reservation, ChangeType changeType, Flight flight, Seat seat) {
        User me = Session.requireRole(UserRole.PASSENGER);
        Reservation r = own(reservation.getReservationId(), me, false);
        Flight f = flightPersistence.findById(flight.getFlightId());
        Seat s = seatPersistence.findById(seat.getSeatId());
        checkChangeRules(r, changeType, f, s);
        if (!s.isAvailable()) {
            throw new AppException("This seat is not available. Please choose another seat.");
        }
        double fareDifference = r.calculateFareDifference(f, s);
        Wallet wallet = walletPersistence.findByUserId(me.getUserId());
        if (fareDifference > 0 && !wallet.hasSufficientBalance(fareDifference)) {
            throw new AppException("Your wallet balance (" + Money.format(wallet.getBalance())
                    + ") is too low for the fare difference of " + Money.format(fareDifference)
                    + ". Top up your wallet or choose another option.");
        }
        return new ChangeQuote(r.getFlight().getFlightNumber(), f.getFlightNumber(), r.getSeat().getSeatNumber(),
                s.getSeatNumber(), r.getFinalAmount(), Money.round2(r.getFinalAmount() + fareDifference),
                fareDifference, wallet.getBalance());
    }

    /**
     * SD4 5.1 modifyReservation(reservation, changeType, flight, seat): 5.1.1 change on the Reservation
     * (releases the old seat, reserves the new one, returns the ReservationChange), then 5.1.3 deduct
     * or 5.1.4 credit the fare difference. The PIN is needed only when the passenger pays more.
     */
    public Reservation modifyReservation(Reservation reservation, ChangeType changeType, Flight flight, Seat seat,
                                         String pin) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return db.inTransaction(() -> {
            Reservation r = own(reservation.getReservationId(), me, true);
            Seat oldSeat = r.getSeat();
            Flight f = flightPersistence.findByIdForUpdate(flight.getFlightId());
            Seat s = seatPersistence.findByIdForUpdate(seat.getSeatId());
            checkChangeRules(r, changeType, f, s);
            if (!s.isAvailable()) {
                throw new AppException("This seat is not available. Please choose another seat.");
            }
            double expected = r.calculateFareDifference(f, s);
            Wallet wallet = walletPersistence.findByUserIdForUpdate(me.getUserId());
            if (expected > 0) {
                WalletController.checkPin(wallet, pin);
                if (!wallet.hasSufficientBalance(expected)) {
                    throw new AppException("Your wallet balance is too low for the fare difference of "
                            + Money.format(expected) + ". Top up your wallet or choose another option.");
                }
            }

            ReservationChange reservationChange = r.change(changeType, f, s);
            double fareDifference = reservationChange.getFareDifference();
            reservationPersistence.update(r);
            seatPersistence.updateStatus(oldSeat.getSeatId(), oldSeat.getStatus());
            seatPersistence.updateStatus(s.getSeatId(), s.getStatus());
            changePersistence.save(reservationChange);
            Transaction transaction = null;
            if (fareDifference > 0) {
                transaction = wallet.deduct(fareDifference, r, "Fare difference for " + r.getReservationId());
            } else if (fareDifference < 0) {
                transaction = wallet.credit(-fareDifference, r, "Fare difference refund for " + r.getReservationId());
            }
            if (transaction != null) {
                walletPersistence.updateBalance(wallet.getWalletId(), wallet.getBalance());
                transactionPersistence.save(transaction);
            }
            flightPersistence.refreshAvailableSeats(reservationChange.getOldFlight().getFlightId());
            if (f.getFlightId() != reservationChange.getOldFlight().getFlightId()) {
                flightPersistence.refreshAvailableSeats(f.getFlightId());
            }
            notifier.notifyPassenger(r.getPassenger(), "Reservation modified", "Reservation " + r.getReservationId()
                    + " now has seat " + s.getSeatNumber() + " on " + f.getFlightNumber() + ".", "BOOKING",
                    r.getReservationId());
            new WaitlistController().processWaitlist(reservationChange.getOldFlight().getFlightId(), oldSeat.getSeatId());
            return r;
        });
    }

    private void checkChangeRules(Reservation r, ChangeType type, Flight f, Seat s) {
        if (type != ChangeType.SEAT && type != ChangeType.FLIGHT) {
            throw new IllegalArgumentException("Choose a seat change or a flight change.");
        }
        if (!r.isEligibleForChange()) {
            throw new AppException("This reservation cannot be modified. Only paid reservations on an open flight "
                    + "can be changed, until 6 hours before departure.");
        }
        if (f == null || !f.isOpenForSale()) {
            throw new AppException("The selected flight is not open for booking.");
        }
        if (s == null || s.getFlightId() != f.getFlightId()) {
            throw new AppException("This seat does not belong to the selected flight.");
        }
        if (s.getSeatId() == r.getSeat().getSeatId()) {
            throw new AppException("Select a different seat.");
        }
        boolean sameFlight = f.getFlightId() == r.getFlight().getFlightId();
        if (type == ChangeType.SEAT && !sameFlight) {
            throw new AppException("A seat change keeps the same flight.");
        }
        if (type == ChangeType.FLIGHT) {
            if (sameFlight) {
                throw new AppException("Select a different flight.");
            }
            if (!f.isSameRoute(r.getFlight())) {
                throw new AppException("The new flight must be on the same route.");
            }
            if (reservationPersistence.travelerHasActive(f.getFlightId(), r.getTraveler().passport())) {
                throw new AppException("This traveler already has a reservation on the selected flight.");
            }
        }
    }

    // ---------- SD5 Cancel Reservation ----------

    /** SD5 1.1 viewReservations + loop 1.1.1 isEligibleForCancellation. */
    public List<Reservation> getCancellableReservations(Passenger passenger) {
        List<Reservation> eligibleList = new ArrayList<>();
        for (Reservation r : viewReservations(passenger)) {
            if (r.isEligibleForCancellation()) {
                eligibleList.add(r);
            }
        }
        return eligibleList;
    }

    /** SD5 2.1 getCancellationDetails(reservation): 2.1.1 calculateFinalAmount, then the fee and refund. */
    public CancellationPolicy.Quote getCancellationDetails(Reservation reservation) {
        User me = Session.requireRole(UserRole.PASSENGER);
        Reservation r = own(reservation.getReservationId(), me, false);
        r.calculateFinalAmount();
        return CancellationPolicy.quote(r, LocalDateTime.now());
    }

    /**
     * SD5 3.1 cancelReservation(reservation): 3.1.1 cancel (3.1.1.1 release the seat),
     * opt [paid] 3.1.3 refund through the PaymentController.
     */
    public Reservation cancelReservation(Reservation reservation) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return db.inTransaction(() -> {
            Reservation r = own(reservation.getReservationId(), me, true);
            CancellationPolicy.Quote quote = CancellationPolicy.quote(r, LocalDateTime.now());
            if (!quote.allowed()) {
                throw new AppException(quote.message());
            }
            boolean paid = r.isPaid();
            r.cancel();
            saveCancellation(r);
            String money = "";
            if (paid && quote.refund() > 0) {
                paymentController.refund(r, quote.refund());
                money = " Refund: " + Money.format(quote.refund())
                        + (quote.fee() > 0 ? " (fee " + Money.format(quote.fee()) + ")." : ".");
            }
            notifier.notifyPassenger(r.getPassenger(), "Reservation cancelled", "Reservation "
                    + r.getReservationId() + " was cancelled. You cancelled it." + money, "BOOKING",
                    r.getReservationId());
            new WaitlistController().processWaitlist(r.getFlight().getFlightId(), r.getSeat().getSeatId());
            return r;
        });
    }

    /** Saves a cancelled reservation, its released seat, the seat count and gives the promo code use back. */
    void saveCancellation(Reservation r) {
        reservationPersistence.update(r);
        seatPersistence.updateStatus(r.getSeat().getSeatId(), r.getSeat().getStatus());
        flightPersistence.refreshAvailableSeats(r.getFlight().getFlightId());
        if (r.getPromoCode() != null) {
            promoPersistence.decrementTimesUsed(r.getPromoCode().getCode());
        }
    }

    // ---------- SD6 Apply Promo Code ----------

    /**
     * SD6 2.1 validatePromoCode(reservation, code): 2.1.1 findByCode, 2.1.3 isValid, 2.1.5 hasReachedLimit,
     * 2.1.7 hasPassengerUsedPromo, 2.1.9 calculateDiscount. Nothing is saved.
     */
    public PromoPreview validatePromoCode(Reservation reservation, String code) {
        User me = Session.requireRole(UserRole.PASSENGER);
        Reservation r = ownPending(reservation.getReservationId(), me, false);
        PromoCode promoCode = checkPromo(r, code, false);
        double discount = promoCode.calculateDiscount(r.getFare());
        if (discount <= r.getDiscountAmount()) {
            throw new AppException("A better discount is already applied to this reservation.");
        }
        return new PromoPreview(promoCode.getCode(), discount, Money.round2(r.getFare() - discount));
    }

    /** SD6 3.1 applyPromoCode(reservation, code): 3.1.1 applyPromo on the Reservation, 3.1.3 incrementUsage. */
    public boolean applyPromoCode(Reservation reservation, String code) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return db.inTransaction(() -> {
            Reservation r = ownPending(reservation.getReservationId(), me, true);
            PromoCode promoCode = checkPromo(r, code, true);
            boolean applied = r.applyPromo(promoCode);
            if (!applied) {
                throw new AppException("A better discount is already applied to this reservation.");
            }
            promoCode.incrementUsage();
            if (!promoPersistence.incrementTimesUsed(promoCode.getCode())) {
                throw new AppException("This promo code has reached its usage limit.");
            }
            reservationPersistence.update(r);
            return true;
        });
    }

    private PromoCode checkPromo(Reservation r, String rawCode, boolean lock) {
        if (r.getPromoCode() != null) {
            throw new AppException("Only one promo code is allowed per reservation.");
        }
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        if (code.isEmpty()) {
            throw new IllegalArgumentException("Enter a promo code.");
        }
        PromoCode promoCode = lock ? promoPersistence.findByCodeForUpdate(code) : promoPersistence.findByCode(code);
        if (promoCode == null) {
            throw new AppException("This promo code is invalid.");
        }
        if (!promoCode.isValid(r.getFlight(), LocalDate.now())) {
            throw new AppException("This promo code has expired or is not valid yet.");
        }
        if (promoCode.hasReachedLimit()) {
            throw new AppException("This promo code has reached its usage limit.");
        }
        if (reservationPersistence.hasPassengerUsedPromo(r.getPassenger().getUserId(), code)) {
            throw new AppException("You have already used this promo code.");
        }
        return promoCode;
    }

    // ---------- payment time limit (sweeper thread, no user session) ----------

    /** Cancels unpaid reservations whose time limit ran out and frees expired seat holds. */
    public void releaseExpired() {
        db.inTransaction(() -> {
            WaitlistController waitlist = new WaitlistController();
            for (Reservation r : reservationPersistence.findExpiredPending()) {
                r.cancelWithoutFee();
                saveCancellation(r);
                notifier.notifyPassenger(r.getPassenger(), "Reservation cancelled", "Reservation "
                        + r.getReservationId() + " was cancelled. The payment time limit ran out.", "BOOKING",
                        r.getReservationId());
                waitlist.processWaitlist(r.getFlight().getFlightId(), r.getSeat().getSeatId());
            }
            for (Seat seat : seatPersistence.findExpiredHolds()) {
                seat.release();
                seatPersistence.update(seat);
                flightPersistence.refreshAvailableSeats(seat.getFlightId());
                waitlist.processWaitlist(seat.getFlightId(), seat.getSeatId());
            }
            return null;
        });
    }

    // ---------- helpers ----------

    private Reservation own(String reservationId, User me, boolean lock) {
        Reservation r = lock ? reservationPersistence.findByIdForUpdate(reservationId)
                : reservationPersistence.findById(reservationId);
        if (r == null) {
            throw new AppException("Reservation not found.");
        }
        if (!r.getPassenger().getUserId().equals(me.getUserId())) {
            throw new SecurityException("You can only access your own reservations.");
        }
        return r;
    }

    private Reservation ownPending(String reservationId, User me, boolean lock) {
        Reservation r = own(reservationId, me, lock);
        if (r.getStatus() != ReservationStatus.PENDING) {
            throw new AppException(r.isPaid() ? "This reservation is already paid."
                    : "This reservation is cancelled.");
        }
        return r;
    }

    private Passenger loadPassenger(User me) {
        if (!(userPersistence.findById(me.getUserId()) instanceof Passenger p)) {
            throw new AppException("Passenger account not found.");
        }
        p.setReservations(reservationPersistence.findByPassenger(p.getUserId()));
        return p;
    }

    private Flight loadFlightWithSeats(int flightId, boolean lock) {
        Flight f = lock ? flightPersistence.findByIdForUpdate(flightId) : flightPersistence.findById(flightId);
        if (f == null) {
            throw new AppException("Flight not found.");
        }
        f.setSeats(seatPersistence.findByFlight(flightId));
        return f;
    }

    /** A passenger holds one seat per flight at a time; seats tied to a reservation are left alone. */
    private void releaseOtherHolds(Flight f, String userId, int keepSeatId) {
        for (Seat other : f.getSeats()) {
            if (other.getSeatId() != keepSeatId && userId.equals(other.getHeldBy())
                    && other.getStatus() == model.enums.SeatStatus.HELD) {
                other.release();
                seatPersistence.update(other);
            }
        }
    }

    private TravelerDetails validated(TravelerDetails t) {
        return new TravelerDetails(false, Validators.requireName(t.name()), Validators.requirePassport(t.passport()),
                Validators.requirePhone(t.phone()), Validators.requireEmail(t.email()));
    }
}
