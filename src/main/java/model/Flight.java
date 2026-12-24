package model;

import model.enums.FlightStatus;
import model.enums.SeatClass;
import model.enums.SeatStatus;
import util.Money;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Class diagram: Flight. Owns its seats and creates them (GRASP Creator, SD9). */
public class Flight {

    public static final int WAITLIST_CLOSE_HOURS = 2;
    private static final double BUSINESS_SURCHARGE = 15_000;
    private static final double LEGROOM_SURCHARGE = 2_500;

    private int flightId;
    private final String flightNumber;
    private LocalDateTime departureDateTime;
    private LocalDateTime arrivalDateTime;
    private double fare;
    private final int totalSeats;
    private int availableSeats;
    private FlightStatus status;
    private LocalDateTime lastStatusUpdate;
    private final List<Seat> seats = new ArrayList<>();
    private Airport departureAirport;
    private Airport arrivalAirport;

    // Not in the class diagram: owning airline and the admin's flat discount for this travel date.
    private final Airline airline;
    private double flatDiscountPercent;

    /** SD9 3.1.4 <<create>> Flight(details, Scheduled). Creates one seat per place (loop 3.1.4.1). */
    public Flight(String flightNumber, Airline airline, Airport departureAirport, Airport arrivalAirport,
                  LocalDateTime departureDateTime, LocalDateTime arrivalDateTime, double fare, int totalSeats,
                  FlightStatus status) {
        this(0, flightNumber, airline, departureAirport, arrivalAirport, departureDateTime, arrivalDateTime,
                fare, totalSeats, totalSeats, status, null, 0);
        createSeats();
    }

    /** Used when a flight is loaded from the database. Seats are attached later with setSeats. */
    public Flight(int flightId, String flightNumber, Airline airline, Airport departureAirport, Airport arrivalAirport,
                  LocalDateTime departureDateTime, LocalDateTime arrivalDateTime, double fare, int totalSeats,
                  int availableSeats, FlightStatus status, LocalDateTime lastStatusUpdate, double flatDiscountPercent) {
        this.flightId = flightId;
        this.flightNumber = flightNumber;
        this.airline = airline;
        this.departureAirport = departureAirport;
        this.arrivalAirport = arrivalAirport;
        this.departureDateTime = departureDateTime;
        this.arrivalDateTime = arrivalDateTime;
        this.fare = fare;
        this.totalSeats = totalSeats;
        this.availableSeats = availableSeats;
        this.status = status;
        this.lastStatusUpdate = lastStatusUpdate;
        this.flatDiscountPercent = flatDiscountPercent;
    }

    /** Six seats per row (A-F). Rows 1-3 are Business when the flight has at least 60 seats; rows 1, 10, 11 have extra legroom. */
    private void createSeats() {
        String letters = "ABCDEF";
        for (int i = 0; i < totalSeats; i++) {
            int row = i / 6 + 1;
            boolean business = totalSeats >= 60 && row <= 3;
            boolean legroom = row == 1 || row == 10 || row == 11;
            Seat seat = new Seat(row + "" + letters.charAt(i % 6), SeatStatus.AVAILABLE);
            seat.configure(business ? SeatClass.BUSINESS : SeatClass.ECONOMY, legroom,
                    business ? BUSINESS_SURCHARGE : (legroom ? LEGROOM_SURCHARGE : 0));
            seats.add(seat);
        }
    }

    /** SD1 2.1.4 / SD3 1.1.1: open for sale and at least one free seat. */
    public boolean isBookable() {
        return isOpenForSale() && availableSeats > 0;
    }

    /** SD3 1.1.3 / SD4 3.1.1. Needs the seats to be loaded. */
    public List<Seat> getAvailableSeats() {
        return seats.stream().filter(Seat::isAvailable).toList();
    }

    /** SD3 2.1.1: the seat with this number, or null. */
    public Seat findSeat(String seatNumber) {
        for (Seat s : seats) {
            if (s.getSeatNumber().equalsIgnoreCase(seatNumber)) {
                return s;
            }
        }
        return null;
    }

    /** Changes the status and returns the log entry for it. Allowed moves are checked by canChangeTo. */
    public FlightHistory changeStatus(FlightStatus s) {
        if (!canChangeTo(s)) {
            throw new IllegalStateException("A flight cannot change from " + status + " to " + s + ".");
        }
        FlightStatus old = status;
        status = s;
        lastStatusUpdate = LocalDateTime.now();
        return new FlightHistory(0, flightId, old, s, lastStatusUpdate, null);
    }

    /** New departure and arrival times. The status stays; the returned log entry records the change. */
    public FlightHistory reschedule(LocalDateTime dep, LocalDateTime arr) {
        if (status != FlightStatus.SCHEDULED && status != FlightStatus.DELAYED) {
            throw new IllegalStateException("Only Scheduled or Delayed flights can be rescheduled.");
        }
        if (dep == null || arr == null || !arr.isAfter(dep)) {
            throw new IllegalArgumentException("The arrival time must be after the departure time.");
        }
        departureDateTime = dep;
        arrivalDateTime = arr;
        return new FlightHistory(0, flightId, status, status, LocalDateTime.now(), null);
    }

    public boolean canChangeTo(FlightStatus to) {
        return switch (status) {
            case SCHEDULED -> to == FlightStatus.DELAYED || to == FlightStatus.CANCELLED || to == FlightStatus.DEPARTED;
            case DELAYED -> to == FlightStatus.SCHEDULED || to == FlightStatus.CANCELLED || to == FlightStatus.DEPARTED;
            case DEPARTED -> to == FlightStatus.ARRIVED;
            case CANCELLED, ARRIVED -> false;
        };
    }

    /** A flight can be sold only while it is Scheduled or Delayed and has not left yet. */
    public boolean isOpenForSale() {
        return (status == FlightStatus.SCHEDULED || status == FlightStatus.DELAYED)
                && departureDateTime.isAfter(LocalDateTime.now());
    }

    public boolean isFull() {
        return availableSeats == 0;
    }

    public boolean isWaitlistOpen() {
        return isFull() && isOpenForSale()
                && LocalDateTime.now().isBefore(departureDateTime.minusHours(WAITLIST_CLOSE_HOURS));
    }

    public boolean isSameRoute(Flight other) {
        return departureAirport.getAirportCode().equals(other.departureAirport.getAirportCode())
                && arrivalAirport.getAirportCode().equals(other.arrivalAirport.getAirportCode());
    }

    public Duration duration() {
        return Duration.between(departureDateTime, arrivalDateTime);
    }

    /** Base fare after the admin's flat discount for the travel date (shown in search results). */
    public double getDiscountedFare() {
        return Money.round2(fare * (1 - flatDiscountPercent / 100.0));
    }

    /** Route, fare and seat count edited by the manager before any reservation exists. */
    public void updateDetails(Airport departureAirport, Airport arrivalAirport, double fare) {
        this.departureAirport = departureAirport;
        this.arrivalAirport = arrivalAirport;
        this.fare = fare;
    }

    public void setSeats(List<Seat> loaded) {
        seats.clear();
        seats.addAll(loaded);
    }

    public void setAvailableSeats(int availableSeats) { this.availableSeats = availableSeats; }
    public void assignId(int flightId) { this.flightId = flightId; }

    public int getFlightId() { return flightId; }
    public String getFlightNumber() { return flightNumber; }
    public Airline getAirline() { return airline; }
    public Airport getDepartureAirport() { return departureAirport; }
    public Airport getArrivalAirport() { return arrivalAirport; }
    public LocalDateTime getDepartureDateTime() { return departureDateTime; }
    public LocalDateTime getArrivalDateTime() { return arrivalDateTime; }
    public double getFare() { return fare; }
    public int getTotalSeats() { return totalSeats; }
    public int getAvailableSeatCount() { return availableSeats; }
    public FlightStatus getStatus() { return status; }
    public LocalDateTime getLastStatusUpdate() { return lastStatusUpdate; }
    public double getFlatDiscountPercent() { return flatDiscountPercent; }
    public List<Seat> getSeats() { return Collections.unmodifiableList(seats); }
}
