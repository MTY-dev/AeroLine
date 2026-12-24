package controller;

import model.Airline;
import model.Airport;
import model.Flight;
import model.FlightDetails;
import model.FlightHistory;
import model.FlightOperationManager;
import model.Passenger;
import model.Reservation;
import model.Seat;
import model.User;
import model.enums.FlightStatus;
import model.enums.UserRole;
import persistence.AirportPersistenceHandler;
import persistence.DataBaseConnection;
import persistence.FlightHistoryPersistenceHandler;
import persistence.FlightPersistenceHandler;
import persistence.ReservationPersistenceHandler;
import persistence.SeatPersistenceHandler;
import services.NotificationService;
import util.AppException;
import util.DateTimeUtil;
import util.IDGenerator;
import util.Session;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Class diagram: FlightManagementController (GRASP Controller). SD9 Manage Flights for the
 * Flight Operation Manager; the Admin can only view flights.
 */
public class FlightManagementController {

    private final NotificationService notifier = new NotificationService();
    private final PaymentController paymentController = new PaymentController();

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final FlightPersistenceHandler flightPersistence = new FlightPersistenceHandler();
    private final SeatPersistenceHandler seatPersistence = new SeatPersistenceHandler();
    private final AirportPersistenceHandler airportPersistence = new AirportPersistenceHandler();
    private final ReservationPersistenceHandler reservationPersistence = new ReservationPersistenceHandler();
    private final FlightHistoryPersistenceHandler historyPersistence = new FlightHistoryPersistenceHandler();
    private final ReservationController reservationController = new ReservationController();

    // ---------- read ----------

    public List<Flight> listFlights() {
        User me = Session.requireRole(UserRole.ADMIN, UserRole.MANAGER);
        return me instanceof FlightOperationManager m
                ? flightPersistence.findByAirline(m.getAirline().getAirlineId())
                : flightPersistence.findAll();
    }

    public Flight getFlight(int flightId) {
        User me = Session.requireRole(UserRole.ADMIN, UserRole.MANAGER);
        return owned(me, flightPersistence.findById(flightId));
    }

    public List<FlightHistory> getHistory(Flight flight) {
        User me = Session.requireRole(UserRole.ADMIN, UserRole.MANAGER);
        owned(me, flightPersistence.findById(flight.getFlightId()));
        return historyPersistence.findByFlight(flight.getFlightId());
    }

    public List<Seat> getSeats(Flight flight) {
        User me = Session.requireRole(UserRole.ADMIN, UserRole.MANAGER);
        owned(me, flightPersistence.findById(flight.getFlightId()));
        return seatPersistence.findByFlight(flight.getFlightId());
    }

    public List<Airport> getAirports() {
        Session.requireRole(UserRole.ADMIN, UserRole.MANAGER);
        return airportPersistence.findAll();
    }

    // ---------- SD9 create ----------

    /**
     * SD9 3.1 createFlight(details): 3.1.1 validateDetails, 3.1.2 findByNumber(flightNumber, departureDate),
     * 3.1.4 &lt;&lt;create&gt;&gt; Flight(details, Scheduled) which creates its seats (loop 3.1.4.1), 3.1.5 save(flight).
     * The flight number is the airline code plus the next number of that airline (e.g. PK313).
     */
    public Flight createFlight(FlightDetails details) {
        FlightOperationManager me = manager();
        validateDetails(details);
        if (details.totalSeats() < 6 || details.totalSeats() > 300) {
            throw new IllegalArgumentException("Total seats must be between 6 and 300.");
        }
        return db.inTransaction(() -> {
            Airline airline = me.getAirline();
            Airport from = requireAirport(details.from());
            Airport to = requireAirport(details.to());
            String flightNumber = IDGenerator.nextFlightNumber(airline.getCode());
            Flight flight = new Flight(flightNumber, airline, from, to, details.departure(), details.arrival(),
                    details.fare(), details.totalSeats(), FlightStatus.SCHEDULED);
            return createFlight(flight);
        });
    }

    /** Class diagram createFlight(f): 3.1.2 the number must be free on that date, then 3.1.5 save(flight). */
    public Flight createFlight(Flight f) {
        FlightOperationManager me = manager();
        if (!me.manages(f)) {
            throw new SecurityException("You can only create flights for your own airline.");
        }
        return db.inTransaction(() -> {
            Flight existingFlight = flightPersistence.findByNumber(f.getFlightNumber(),
                    f.getDepartureDateTime().toLocalDate());
            if (existingFlight != null) {
                throw new AppException("Flight " + f.getFlightNumber() + " already exists on this date.");
            }
            flightPersistence.save(f);
            return f;
        });
    }

    // ---------- update, reschedule, cancel ----------

    /**
     * Manager edits a flight from the form: route and fare through updateFlight,
     * new times through rescheduleFlight (passengers are told).
     */
    public Flight updateFlight(Flight flight, FlightDetails details) {
        FlightOperationManager me = manager();
        validateDetails(details);
        return db.inTransaction(() -> {
            Flight f = owned(me, flightPersistence.findByIdForUpdate(flight.getFlightId()));
            boolean routeChanged = !details.from().equals(f.getDepartureAirport().getAirportCode())
                    || !details.to().equals(f.getArrivalAirport().getAirportCode());
            if (routeChanged && !reservationPersistence.findActiveByFlight(f.getFlightId()).isEmpty()) {
                throw new AppException("The route cannot be changed while the flight has reservations.");
            }
            f.updateDetails(requireAirport(details.from()), requireAirport(details.to()), details.fare());
            updateFlight(f);
            boolean timeChanged = !details.departure().equals(f.getDepartureDateTime())
                    || !details.arrival().equals(f.getArrivalDateTime());
            if (timeChanged) {
                rescheduleFlight(f, details.departure(), details.arrival());
            }
            return f;
        });
    }

    /** Class diagram updateFlight(f): saves route, times and fare of a Scheduled or Delayed flight. */
    public void updateFlight(Flight f) {
        FlightOperationManager me = manager();
        owned(me, f);
        if (f.getStatus() != FlightStatus.SCHEDULED && f.getStatus() != FlightStatus.DELAYED) {
            throw new AppException("Only Scheduled or Delayed flights can be updated.");
        }
        flightPersistence.update(f);
    }

    /** Class diagram rescheduleFlight(f, dep, arr): Flight.reschedule logs the change; passengers are told. */
    public void rescheduleFlight(Flight f, LocalDateTime dep, LocalDateTime arr) {
        FlightOperationManager me = manager();
        owned(me, f);
        db.inTransaction(() -> {
            boolean dateChanged = !dep.toLocalDate().equals(f.getDepartureDateTime().toLocalDate());
            if (dateChanged && flightPersistence.findByNumber(f.getFlightNumber(), dep.toLocalDate()) != null) {
                throw new AppException("Flight " + f.getFlightNumber() + " already exists on that date.");
            }
            FlightHistory log = f.reschedule(dep, arr);
            log.recordChangedBy(me.getUserId());
            flightPersistence.update(f);
            historyPersistence.save(log);
            notifier.notifyPassengers(passengersOf(f), "Flight rescheduled", "Flight " + f.getFlightNumber()
                    + " now departs " + DateTimeUtil.dateTime(dep) + " and arrives " + DateTimeUtil.dateTime(arr) + ".",
                    "FLIGHT");
            return null;
        });
    }

    /**
     * Class diagram cancelFlight(f): the status becomes Cancelled and is logged. Paid passengers get
     * alternative-flight offers (Disruption Manager); everyone else, and paid passengers with no
     * alternative, is cancelled and refunded in full through the PaymentController.
     */
    public void cancelFlight(Flight f) {
        FlightOperationManager me = manager();
        db.inTransaction(() -> {
            Flight flight = owned(me, flightPersistence.findByIdForUpdate(f.getFlightId()));
            FlightHistory log = flight.changeStatus(FlightStatus.CANCELLED);
            log.recordChangedBy(me.getUserId());
            flightPersistence.updateStatus(flight.getFlightId(), flight.getStatus());
            historyPersistence.save(log);
            for (Reservation r : new DisruptionController().runDisruption(flight)) {
                cancelAndRefund(r, "The airline cancelled the flight and no alternative was available. Full refund.");
            }
            new WaitlistController().expireWaitlist(flight.getFlightId());
            return null;
        });
    }

    /** Delayed, Departed, Arrived or back to Scheduled. Cancelled goes through cancelFlight. */
    public Flight changeStatus(Flight f, FlightStatus newStatus) {
        if (newStatus == FlightStatus.CANCELLED) {
            cancelFlight(f);
            return flightPersistence.findById(f.getFlightId());
        }
        FlightOperationManager me = manager();
        return db.inTransaction(() -> {
            Flight flight = owned(me, flightPersistence.findByIdForUpdate(f.getFlightId()));
            FlightHistory log = flight.changeStatus(newStatus);
            log.recordChangedBy(me.getUserId());
            flightPersistence.updateStatus(flight.getFlightId(), newStatus);
            historyPersistence.save(log);
            if (newStatus == FlightStatus.DELAYED) {
                new DisruptionController().runDisruption(flight);
            } else {
                notifier.notifyPassengers(passengersOf(flight), "Flight status update",
                        "Flight " + flight.getFlightNumber() + " is now " + newStatus + ".", "FLIGHT");
            }
            if (newStatus == FlightStatus.DEPARTED) {
                new WaitlistController().expireWaitlist(flight.getFlightId());
            }
            return flight;
        });
    }

    /** A flight with reservations cannot be removed; cancel it instead (this keeps the history and refunds). */
    public void removeFlight(Flight f) {
        FlightOperationManager me = manager();
        db.inTransaction(() -> {
            Flight flight = owned(me, flightPersistence.findByIdForUpdate(f.getFlightId()));
            if (flightPersistence.countReservations(flight.getFlightId()) > 0) {
                throw new AppException("This flight has reservations. Change its status to Cancelled instead.");
            }
            flightPersistence.delete(flight.getFlightId());
            return null;
        });
    }

    /** Cancels one reservation of a cancelled flight without a fee and refunds what was paid. */
    void cancelAndRefund(Reservation r, String reason) {
        boolean paid = r.isPaid();
        double amount = r.getFinalAmount();
        r.cancelWithoutFee();
        reservationController.saveCancellation(r);
        if (paid && amount > 0) {
            paymentController.refund(r, amount);
        }
        notifier.notifyPassenger(r.getPassenger(), "Reservation cancelled", "Reservation " + r.getReservationId()
                + " was cancelled. " + reason, "BOOKING", r.getReservationId());
    }

    // ---------- helpers ----------

    /** SD9 3.1.1 */
    private void validateDetails(FlightDetails d) {
        if (d == null || d.from() == null || d.to() == null || d.from().isBlank() || d.to().isBlank()) {
            throw new IllegalArgumentException("Select the departure and arrival airports.");
        }
        if (d.from().equals(d.to())) {
            throw new IllegalArgumentException("Departure and arrival airports must be different.");
        }
        if (d.departure() == null || d.arrival() == null) {
            throw new IllegalArgumentException("Enter the departure and arrival date and time.");
        }
        if (!d.departure().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("The departure must be in the future.");
        }
        if (!d.arrival().isAfter(d.departure())) {
            throw new IllegalArgumentException("The arrival must be after the departure.");
        }
        if (d.fare() <= 0 || d.fare() > 1_000_000) {
            throw new IllegalArgumentException("The fare must be greater than zero and at most PKR 1,000,000.");
        }
    }

    private FlightOperationManager manager() {
        if (!(Session.requireRole(UserRole.MANAGER) instanceof FlightOperationManager m)) {
            throw new SecurityException("Manager account not found.");
        }
        return m;
    }

    /** A manager only works on the flights of his or her airline; the Admin sees all. */
    private Flight owned(User me, Flight f) {
        if (f == null) {
            throw new AppException("Flight not found.");
        }
        if (me instanceof FlightOperationManager m && !m.manages(f)) {
            throw new SecurityException("This flight belongs to another airline.");
        }
        return f;
    }

    private Airport requireAirport(String code) {
        Airport a = airportPersistence.findById(code);
        if (a == null) {
            throw new IllegalArgumentException("Unknown airport: " + code);
        }
        return a;
    }

    private List<Passenger> passengersOf(Flight f) {
        return reservationPersistence.findActiveByFlight(f.getFlightId()).stream().map(Reservation::getPassenger).toList();
    }
}
