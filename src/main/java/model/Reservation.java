package model;

import model.enums.ChangeType;
import model.enums.ReservationStatus;
import util.Money;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Class diagram: Reservation. Knows its passenger, flight, seat and promo code and owns the rules
 * about its own amounts and state (Information Expert).
 *
 * reservationId is a String ("RES-000001") because the database key is VARCHAR; the diagram shows int.
 */
public class Reservation {

    public static final int PAYMENT_MINUTES = 10;

    private String reservationId;
    private LocalDateTime reservationDate;
    private double fare;
    private double finalAmount;
    private ReservationStatus status;
    private LocalDateTime paymentDeadline;
    private LocalDate cancellationDate;
    private Passenger passenger;
    private Flight flight;
    private Seat seat;
    private PromoCode promoCode;

    // Not in the class diagram: discount and fee amounts, and the person who flies (may differ from the account holder).
    private double discountAmount;
    private double cancellationFee;
    private TravelerDetails traveler;

    /**
     * SD3 3.1.1.1 <<create>> Reservation(flight, seat, Pending). Fare = flight fare + seat surcharge,
     * minus the admin's flat discount for the travel date. A pending reservation must be paid within 10 minutes.
     */
    Reservation(Passenger passenger, Flight flight, Seat seat, ReservationStatus status, TravelerDetails traveler) {
        this.passenger = passenger;
        this.flight = flight;
        this.seat = seat;
        this.status = status;
        this.traveler = traveler;
        this.reservationDate = LocalDateTime.now();
        this.fare = Money.round2(flight.getFare() + seat.getSurcharge());
        this.discountAmount = Money.round2(fare * flight.getFlatDiscountPercent() / 100.0);
        this.paymentDeadline = status == ReservationStatus.PENDING
                ? reservationDate.plusMinutes(PAYMENT_MINUTES) : null;
        calculateFinalAmount();
    }

    /** Used when a reservation is loaded from the database. */
    public Reservation(String reservationId, Passenger passenger, Flight flight, Seat seat, PromoCode promoCode,
                       LocalDateTime reservationDate, double fare, double discountAmount, double finalAmount,
                       ReservationStatus status, LocalDateTime paymentDeadline, LocalDate cancellationDate,
                       double cancellationFee, TravelerDetails traveler) {
        this.reservationId = reservationId;
        this.passenger = passenger;
        this.flight = flight;
        this.seat = seat;
        this.promoCode = promoCode;
        this.reservationDate = reservationDate;
        this.fare = fare;
        this.discountAmount = discountAmount;
        this.finalAmount = finalAmount;
        this.status = status;
        this.paymentDeadline = paymentDeadline;
        this.cancellationDate = cancellationDate;
        this.cancellationFee = cancellationFee;
        this.traveler = traveler;
    }

    /** SD7 2.1.7: the reservation is paid. */
    public void confirm() {
        if (status != ReservationStatus.PENDING) {
            throw new IllegalStateException("Only a pending reservation can be confirmed.");
        }
        status = ReservationStatus.CONFIRMED;
        paymentDeadline = null;
    }

    /** SD5 3.1.1: cancelled by the passenger. The fee follows the cancellation policy; the seat is released (3.1.1.1). */
    public void cancel() {
        CancellationPolicy.Quote quote = CancellationPolicy.quote(this, LocalDateTime.now());
        if (!quote.allowed()) {
            throw new IllegalStateException(quote.message());
        }
        cancelWithFee(quote.fee());
    }

    /** Cancelled by the system (payment time ran out, airline cancelled the flight): no fee. */
    public void cancelWithoutFee() {
        if (status == ReservationStatus.CANCELLED) {
            throw new IllegalStateException("This reservation is already cancelled.");
        }
        cancelWithFee(0);
    }

    private void cancelWithFee(double fee) {
        status = ReservationStatus.CANCELLED;
        cancellationDate = LocalDate.now();
        cancellationFee = fee;
        seat.release();
    }

    /**
     * SD6 3.1.1: applies the code when it gives a bigger discount than the current one.
     * Only one promo code per reservation; discounts never add up.
     */
    public boolean applyPromo(PromoCode code) {
        if (promoCode != null || status != ReservationStatus.PENDING) {
            return false;
        }
        double discount = code.calculateDiscount(fare);
        if (discount <= discountAmount) {
            return false;
        }
        promoCode = code;
        discountAmount = discount;
        calculateFinalAmount();
        return true;
    }

    /** SD3 4.1.1, SD5 2.1.1, SD6 3.1.1.3, SD7 1.1.1: amount to pay = fare minus discount. */
    public double calculateFinalAmount() {
        finalAmount = Money.round2(fare - discountAmount);
        return finalAmount;
    }

    /** SD7 2.1.1 */
    public boolean isPaymentExpired() {
        return status == ReservationStatus.PENDING
                && (paymentDeadline == null || paymentDeadline.isBefore(LocalDateTime.now()));
    }

    /** SD4 1.1.1: paid, flight still open, at least 6 hours before departure. */
    public boolean isEligibleForChange() {
        return CancellationPolicy.canModify(this, LocalDateTime.now());
    }

    /** SD5 1.1.1 */
    public boolean isEligibleForCancellation() {
        return CancellationPolicy.quote(this, LocalDateTime.now()).allowed();
    }

    /** SD4 4.1.3: new amount minus the amount already paid (positive = passenger pays more). */
    public double calculateFareDifference(Flight f, Seat s) {
        return Money.round2(newFinalAmount(f, s) - finalAmount);
    }

    /**
     * SD4 5.1.1: moves the reservation to another seat or flight, releases the old seat (5.1.1.1),
     * reserves the new one (5.1.1.2) and returns the ReservationChange (5.1.2).
     * A DISRUPTION change (airline moved the passenger) keeps the price.
     */
    public ReservationChange change(ChangeType type, Flight f, Seat s) {
        if (type != ChangeType.DISRUPTION && !isEligibleForChange()) {
            throw new IllegalStateException("This reservation cannot be modified. Only paid reservations on an "
                    + "open flight can be changed, until 6 hours before departure.");
        }
        if (s.isSameSeat(seat)) {
            throw new IllegalArgumentException("Select a different seat.");
        }
        double difference = type == ChangeType.DISRUPTION ? 0 : calculateFareDifference(f, s);
        if (type != ChangeType.DISRUPTION) {
            double newFare = Money.round2(f.getFare() + s.getSurcharge());
            discountAmount = newDiscount(f, newFare);
            fare = newFare;
            calculateFinalAmount();
        }
        Flight oldFlight = flight;
        Seat oldSeat = seat;
        oldSeat.release();
        s.reserve();
        flight = f;
        seat = s;
        status = ReservationStatus.MODIFIED;
        return new ReservationChange(reservationId, type, oldFlight, f, oldSeat, s, difference);
    }

    private double newFinalAmount(Flight f, Seat s) {
        double newFare = Money.round2(f.getFare() + s.getSurcharge());
        return Money.round2(newFare - newDiscount(f, newFare));
    }

    /** A promo code keeps applying to the new fare; otherwise the flat discount of the new travel date applies. */
    private double newDiscount(Flight f, double newFare) {
        return promoCode != null
                ? promoCode.calculateDiscount(newFare)
                : Money.round2(newFare * f.getFlatDiscountPercent() / 100.0);
    }

    public boolean isActive() {
        return status != ReservationStatus.CANCELLED;
    }

    public boolean isPaid() {
        return status == ReservationStatus.CONFIRMED || status == ReservationStatus.MODIFIED;
    }

    /** Set by the persistence layer when the reservation is first saved. */
    public void assignId(String reservationId) {
        if (this.reservationId != null) {
            throw new IllegalStateException("The reservation already has an id.");
        }
        this.reservationId = reservationId;
    }

    void attachPassenger(Passenger p) {
        this.passenger = p;
    }

    public String getReservationId() { return reservationId; }
    public LocalDateTime getReservationDate() { return reservationDate; }
    public double getFare() { return fare; }
    public double getFinalAmount() { return finalAmount; }
    public double getDiscountAmount() { return discountAmount; }
    public ReservationStatus getStatus() { return status; }
    public LocalDateTime getPaymentDeadline() { return paymentDeadline; }
    public LocalDate getCancellationDate() { return cancellationDate; }
    public double getCancellationFee() { return cancellationFee; }
    public Passenger getPassenger() { return passenger; }
    public Flight getFlight() { return flight; }
    public Seat getSeat() { return seat; }
    public PromoCode getPromoCode() { return promoCode; }
    public TravelerDetails getTraveler() { return traveler; }
}
