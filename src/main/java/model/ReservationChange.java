package model;

import model.enums.ChangeType;

import java.time.LocalDateTime;

/** Class diagram: ReservationChange. Created by Reservation.change (GRASP Creator). */
public class ReservationChange {

    private int changeId;
    private final ChangeType changeType;
    private final Flight oldFlight;
    private final Flight newFlight;
    private final Seat oldSeat;
    private final Seat newSeat;
    private final double fareDifference;
    private final LocalDateTime changeDate;

    // Not in the class diagram: the owning reservation, and the numbers kept in reservation_changes
    // (history rows are loaded without the full Flight and Seat objects).
    private final String reservationId;
    private final String oldSeatNumber;
    private final String newSeatNumber;
    private final String oldFlightNumber;
    private final String newFlightNumber;

    ReservationChange(String reservationId, ChangeType changeType, Flight oldFlight, Flight newFlight,
                      Seat oldSeat, Seat newSeat, double fareDifference) {
        this.changeId = 0;
        this.reservationId = reservationId;
        this.changeType = changeType;
        this.oldFlight = oldFlight;
        this.newFlight = newFlight;
        this.oldSeat = oldSeat;
        this.newSeat = newSeat;
        this.fareDifference = fareDifference;
        this.changeDate = LocalDateTime.now();
        this.oldSeatNumber = oldSeat.getSeatNumber();
        this.newSeatNumber = newSeat.getSeatNumber();
        this.oldFlightNumber = oldFlight.getFlightNumber();
        this.newFlightNumber = newFlight.getFlightNumber();
    }

    /** Used when a change is loaded from the database. */
    public ReservationChange(int changeId, String reservationId, ChangeType changeType, String oldSeatNumber,
                             String newSeatNumber, String oldFlightNumber, String newFlightNumber,
                             double fareDifference, LocalDateTime changeDate) {
        this.changeId = changeId;
        this.reservationId = reservationId;
        this.changeType = changeType;
        this.oldFlight = null;
        this.newFlight = null;
        this.oldSeat = null;
        this.newSeat = null;
        this.oldSeatNumber = oldSeatNumber;
        this.newSeatNumber = newSeatNumber;
        this.oldFlightNumber = oldFlightNumber;
        this.newFlightNumber = newFlightNumber;
        this.fareDifference = fareDifference;
        this.changeDate = changeDate;
    }

    public void assignId(int changeId) { this.changeId = changeId; }

    public int getChangeId() { return changeId; }
    public String getReservationId() { return reservationId; }
    public ChangeType getChangeType() { return changeType; }
    public Flight getOldFlight() { return oldFlight; }
    public Flight getNewFlight() { return newFlight; }
    public Seat getOldSeat() { return oldSeat; }
    public Seat getNewSeat() { return newSeat; }
    public String getOldSeatNumber() { return oldSeatNumber; }
    public String getNewSeatNumber() { return newSeatNumber; }
    public String getOldFlightNumber() { return oldFlightNumber; }
    public String getNewFlightNumber() { return newFlightNumber; }
    public double getFareDifference() { return fareDifference; }
    public LocalDateTime getChangeDate() { return changeDate; }
}
