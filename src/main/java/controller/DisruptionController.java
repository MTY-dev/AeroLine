package controller;

import model.DisruptionOffer;
import model.Flight;
import model.FlightOperationManager;
import model.Reservation;
import model.ReservationChange;
import model.Seat;
import model.User;
import model.enums.ChangeType;
import model.enums.FlightStatus;
import model.enums.OfferStatus;
import model.enums.UserRole;
import persistence.DataBaseConnection;
import persistence.DisruptionOfferPersistenceHandler;
import persistence.FlightPersistenceHandler;
import persistence.ReservationChangePersistenceHandler;
import persistence.ReservationPersistenceHandler;
import persistence.SeatPersistenceHandler;
import services.NotificationService;
import util.AppException;
import util.Session;

import java.util.ArrayList;
import java.util.List;

/**
 * Disruption Manager (not in the sequence diagrams). A Delayed or Cancelled flight gets alternative-flight
 * offers (same route, no extra fare) for every paid reservation; the passenger accepts with one click and the
 * move is a ReservationChange of type DISRUPTION.
 */
public class DisruptionController {

    private static final int MAX_OFFERS = 3;

    public record DisruptionCase(Reservation reservation, int openOffers) {
    }

    public record OfferDetails(DisruptionOffer offer, Flight flight) {
    }

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final FlightPersistenceHandler flightPersistence = new FlightPersistenceHandler();
    private final SeatPersistenceHandler seatPersistence = new SeatPersistenceHandler();
    private final ReservationPersistenceHandler reservationPersistence = new ReservationPersistenceHandler();
    private final ReservationChangePersistenceHandler changePersistence = new ReservationChangePersistenceHandler();
    private final DisruptionOfferPersistenceHandler offers = new DisruptionOfferPersistenceHandler();
    private final NotificationService notifier = new NotificationService();

    public List<DisruptionCase> getAffected(Flight flight) {
        ownFlight(flight.getFlightId());
        List<DisruptionCase> result = new ArrayList<>();
        for (Reservation r : reservationPersistence.findActiveByFlight(flight.getFlightId())) {
            result.add(new DisruptionCase(r, offers.findOpenByReservation(r.getReservationId()).size()));
        }
        return result;
    }

    /** Re-runs the disruption steps for a Delayed or Cancelled flight. Returns the number of affected reservations. */
    public int notifyAffected(Flight flight) {
        return db.inTransaction(() -> {
            Flight f = ownFlight(flight.getFlightId());
            if (f.getStatus() != FlightStatus.DELAYED && f.getStatus() != FlightStatus.CANCELLED) {
                throw new AppException("The Disruption Manager works on Delayed or Cancelled flights only.");
            }
            FlightManagementController fm = new FlightManagementController();
            for (Reservation r : runDisruption(f)) {
                fm.cancelAndRefund(r, "The airline cancelled the flight and no alternative was available. Full refund.");
            }
            return reservationPersistence.findActiveByFlight(f.getFlightId()).size();
        });
    }

    /** Cancelled flight: full refund for everybody who did not accept an alternative. */
    public int refundUnresolved(Flight flight) {
        return db.inTransaction(() -> {
            Flight f = ownFlight(flight.getFlightId());
            if (f.getStatus() != FlightStatus.CANCELLED) {
                throw new AppException("Refunds in bulk are only possible for a Cancelled flight.");
            }
            List<Reservation> open = reservationPersistence.findActiveByFlight(f.getFlightId());
            FlightManagementController fm = new FlightManagementController();
            for (Reservation r : open) {
                offers.expireOpen(r.getReservationId());
                fm.cancelAndRefund(r, "The airline cancelled the flight. Full refund.");
            }
            return open.size();
        });
    }

    /**
     * Called inside the status-change transaction. Creates offers for paid reservations and tells passengers.
     * Returns the reservations that must be cancelled with a full refund (cancelled flight: unpaid ones,
     * and paid ones with no alternative). A delayed flight returns none.
     */
    List<Reservation> runDisruption(Flight flight) {
        boolean cancelled = flight.getStatus() == FlightStatus.CANCELLED;
        List<Flight> alternatives = flightPersistence.findAlternatives(flight);
        List<Reservation> toCancel = new ArrayList<>();
        for (Reservation r : reservationPersistence.findActiveByFlight(flight.getFlightId())) {
            if (!offers.findOpenByReservation(r.getReservationId()).isEmpty()) {
                continue;   // already offered
            }
            if (!r.isPaid()) {
                if (cancelled) {
                    toCancel.add(r);
                } else {
                    notifier.notifyPassenger(r.getPassenger(), "Flight delayed", "Flight " + flight.getFlightNumber()
                            + " is delayed. Your reservation " + r.getReservationId()
                            + " is still waiting for payment.", "DISRUPTION", null);
                }
                continue;
            }
            List<Flight> usable = new ArrayList<>();
            for (Flight alt : alternatives) {
                if (usable.size() < MAX_OFFERS
                        && !reservationPersistence.travelerHasActive(alt.getFlightId(), r.getTraveler().passport())) {
                    usable.add(alt);
                }
            }
            if (usable.isEmpty()) {
                if (cancelled) {
                    toCancel.add(r);
                } else {
                    notifier.notifyPassenger(r.getPassenger(), "Flight delayed", "Flight " + flight.getFlightNumber()
                            + " is delayed. No alternative flight is available right now.", "DISRUPTION", null);
                }
                continue;
            }
            for (Flight alt : usable) {
                offers.insert(new DisruptionOffer(0, r.getReservationId(), alt.getFlightId(), OfferStatus.OFFERED, null));
            }
            String text = cancelled
                    ? "Flight " + flight.getFlightNumber() + " was cancelled. Move reservation " + r.getReservationId()
                    + " to an alternative flight at no extra cost, or cancel it for a full refund."
                    : "Flight " + flight.getFlightNumber() + " is delayed. You can move reservation "
                    + r.getReservationId() + " to an alternative flight at no extra cost.";
            notifier.notifyPassenger(r.getPassenger(), cancelled ? "Flight cancelled" : "Flight delayed", text,
                    "DISRUPTION", r.getReservationId());
        }
        return toCancel;
    }

    public List<OfferDetails> getOffers(Reservation reservation) {
        User me = Session.requireRole(UserRole.PASSENGER);
        Reservation r = reservationPersistence.findById(reservation.getReservationId());
        if (r == null) {
            throw new AppException("Reservation not found.");
        }
        if (!r.getPassenger().getUserId().equals(me.getUserId())) {
            throw new SecurityException("You can only see offers for your own reservations.");
        }
        List<OfferDetails> result = new ArrayList<>();
        for (DisruptionOffer o : offers.findOpenByReservation(r.getReservationId())) {
            Flight f = flightPersistence.findById(o.altFlightId());
            if (f != null) {
                result.add(new OfferDetails(o, f));
            }
        }
        return result;
    }

    /** One click: the reservation moves to the alternative flight (Reservation.change with DISRUPTION keeps the price). */
    public Reservation acceptOffer(DisruptionOffer offer) {
        User me = Session.requireRole(UserRole.PASSENGER);
        return db.inTransaction(() -> {
            DisruptionOffer o = offers.findById(offer.offerId());
            if (o == null || o.status() != OfferStatus.OFFERED) {
                throw new AppException("This offer is no longer available.");
            }
            Reservation r = reservationPersistence.findByIdForUpdate(o.reservationId());
            if (r == null || !r.getPassenger().getUserId().equals(me.getUserId())) {
                throw new SecurityException("You can only accept offers for your own reservations.");
            }
            if (!r.isPaid()) {
                throw new AppException("This reservation is no longer active.");
            }
            Flight alt = flightPersistence.findByIdForUpdate(o.altFlightId());
            if (alt == null || !alt.isBookable()) {
                throw new AppException("The alternative flight is no longer available. "
                        + "Choose another one or cancel for a refund.");
            }
            if (reservationPersistence.travelerHasActive(alt.getFlightId(), r.getTraveler().passport())) {
                throw new AppException("This traveler already has a reservation on that flight.");
            }
            Seat oldSeat = r.getSeat();
            Seat newSeat = pickSeat(alt.getFlightId(), oldSeat.getSeatNumber());
            int oldFlightId = r.getFlight().getFlightId();
            ReservationChange change = r.change(ChangeType.DISRUPTION, alt, newSeat);
            reservationPersistence.update(r);
            seatPersistence.updateStatus(oldSeat.getSeatId(), oldSeat.getStatus());
            seatPersistence.updateStatus(newSeat.getSeatId(), newSeat.getStatus());
            changePersistence.save(change);
            offers.setStatus(o.offerId(), OfferStatus.ACCEPTED);
            offers.expireOpen(r.getReservationId());
            flightPersistence.refreshAvailableSeats(oldFlightId);
            flightPersistence.refreshAvailableSeats(alt.getFlightId());
            notifier.notifyPassenger(r.getPassenger(), "Alternative flight booked", "Reservation "
                    + r.getReservationId() + " moved to " + alt.getFlightNumber() + ", seat " + newSeat.getSeatNumber()
                    + ", at no extra cost.", "BOOKING", r.getReservationId());
            new WaitlistController().processWaitlist(oldFlightId, oldSeat.getSeatId());
            return r;
        });
    }

    public void declineOffer(DisruptionOffer offer) {
        User me = Session.requireRole(UserRole.PASSENGER);
        db.inTransaction(() -> {
            DisruptionOffer o = offers.findById(offer.offerId());
            if (o == null) {
                throw new AppException("Offer not found.");
            }
            Reservation r = reservationPersistence.findById(o.reservationId());
            if (r == null || !r.getPassenger().getUserId().equals(me.getUserId())) {
                throw new SecurityException("You can only change offers for your own reservations.");
            }
            if (o.status() == OfferStatus.OFFERED) {
                offers.setStatus(o.offerId(), OfferStatus.DECLINED);
            }
            return null;
        });
    }

    /** Same seat number if it is free on the new flight, otherwise the first free seat. */
    private Seat pickSeat(int flightId, String preferredNumber) {
        Seat same = seatPersistence.findByNumberForUpdate(flightId, preferredNumber);
        if (same != null && same.isAvailable()) {
            return same;
        }
        return seatPersistence.findAvailableByFlight(flightId).stream().findFirst()
                .map(s -> seatPersistence.findByIdForUpdate(s.getSeatId()))
                .orElseThrow(() -> new AppException("No free seat on the alternative flight."));
    }

    private Flight ownFlight(int flightId) {
        if (!(Session.requireRole(UserRole.MANAGER) instanceof FlightOperationManager m)) {
            throw new SecurityException("Manager account not found.");
        }
        Flight f = flightPersistence.findById(flightId);
        if (f == null) {
            throw new AppException("Flight not found.");
        }
        if (!m.manages(f)) {
            throw new SecurityException("This flight belongs to another airline.");
        }
        return f;
    }
}
