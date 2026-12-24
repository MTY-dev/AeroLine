package model;

import model.enums.SeatClass;
import model.enums.SeatStatus;

import java.time.LocalDateTime;
import java.util.Objects;

/** Class diagram: Seat. */
public class Seat {

    private int seatId;
    private String seatNumber;
    private SeatStatus status;

    // Not in the class diagram: cabin, price add-on and the 10-minute hold used by the seat map.
    private int flightId;
    private SeatClass seatClass;
    private boolean extraLegroom;
    private double surcharge;
    private String heldBy;
    private LocalDateTime holdExpiry;

    /** SD9 3.1.4.1 <<create>> Seat(seatNumber, Available). Cabin and surcharge are set by the Flight that creates it. */
    public Seat(String seatNumber, SeatStatus status) {
        this(0, 0, seatNumber, SeatClass.ECONOMY, false, 0, status, null, null);
    }

    /** Used when a seat is loaded from the database. */
    public Seat(int seatId, int flightId, String seatNumber, SeatClass seatClass, boolean extraLegroom,
                double surcharge, SeatStatus status, String heldBy, LocalDateTime holdExpiry) {
        this.seatId = seatId;
        this.flightId = flightId;
        this.seatNumber = seatNumber;
        this.seatClass = seatClass;
        this.extraLegroom = extraLegroom;
        this.surcharge = surcharge;
        this.status = status;
        this.heldBy = heldBy;
        this.holdExpiry = holdExpiry;
    }

    /** Free for anybody: Available, or a hold that has already run out. */
    public Boolean isAvailable() {
        return status == SeatStatus.AVAILABLE || (status == SeatStatus.HELD && holdExpired());
    }

    /** Free for this user: available, or held by this user and the hold is still running. */
    public boolean isAvailableFor(String userId) {
        return isAvailable() || (status == SeatStatus.HELD && !holdExpired() && Objects.equals(heldBy, userId));
    }

    /** SD3 3.1.1.2 / SD4 5.1.1.2: the seat now belongs to a reservation. */
    public void reserve() {
        if (status == SeatStatus.BOOKED) {
            throw new IllegalStateException("Seat " + seatNumber + " is already booked.");
        }
        status = SeatStatus.BOOKED;
        heldBy = null;
        holdExpiry = null;
    }

    /** SD4 5.1.1.1 / SD5 3.1.1.1: the seat is free again. */
    public void release() {
        status = SeatStatus.AVAILABLE;
        heldBy = null;
        holdExpiry = null;
    }

    /** Keeps the seat for one user while he or she fills in the booking (SD3 step 2). */
    public void hold(String userId, LocalDateTime until) {
        if (!isAvailableFor(userId)) {
            throw new IllegalStateException("Seat " + seatNumber + " is not available.");
        }
        status = SeatStatus.HELD;
        heldBy = userId;
        holdExpiry = until;
    }

    /** True while another user's hold is still running (shown amber on the seat map). */
    public boolean isHeldByOther(String userId) {
        return status == SeatStatus.HELD && !holdExpired() && !Objects.equals(heldBy, userId);
    }

    private boolean holdExpired() {
        return holdExpiry == null || holdExpiry.isBefore(LocalDateTime.now());
    }

    /** Same seat: same database id, or (before it is saved) the same object. */
    public boolean isSameSeat(Seat other) {
        if (other == null) {
            return false;
        }
        return seatId != 0 && other.seatId != 0 ? seatId == other.seatId : this == other;
    }

    public int row() {
        return Integer.parseInt(seatNumber.substring(0, seatNumber.length() - 1));
    }

    public char letter() {
        return seatNumber.charAt(seatNumber.length() - 1);
    }

    /** Cabin layout chosen by the Flight that creates the seat. */
    void configure(SeatClass seatClass, boolean extraLegroom, double surcharge) {
        this.seatClass = seatClass;
        this.extraLegroom = extraLegroom;
        this.surcharge = surcharge;
    }

    /** Set by the persistence layer after the INSERT. */
    public void assignIds(int seatId, int flightId) {
        this.seatId = seatId;
        this.flightId = flightId;
    }

    public int getSeatId() { return seatId; }
    public int getFlightId() { return flightId; }
    public String getSeatNumber() { return seatNumber; }
    public SeatClass getSeatClass() { return seatClass; }
    public boolean isExtraLegroom() { return extraLegroom; }
    public double getSurcharge() { return surcharge; }
    public SeatStatus getStatus() { return status; }
    public String getHeldBy() { return heldBy; }
    public LocalDateTime getHoldExpiry() { return holdExpiry; }
}
