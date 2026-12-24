package services;

import model.Reservation;
import model.enums.FlightStatus;
import util.AppException;

import java.time.LocalDateTime;

/** Boarding pass for a paid reservation (not in the class diagram). */
public class BoardingPassService {

    private static final int BOARDING_MINUTES_BEFORE = 45;

    public record BoardingPass(String reservationId, String travelerName, String passport, String flightNumber,
                               String airline, String from, String fromCity, String to, String toCity,
                               LocalDateTime departure,
                               LocalDateTime arrival, String seat, String seatClass, String gate,
                               LocalDateTime boardingTime, String qrText) {
    }

    public BoardingPass create(Reservation r) {
        if (r.getTraveler() == null || r.getTraveler().name() == null || r.getSeat() == null) {
            throw new AppException("This reservation is missing traveler or seat data, so no boarding pass can be made.");
        }
        if (!r.isPaid()) {
            throw new AppException("A boarding pass is available only for paid reservations.");
        }
        if (r.getFlight().getStatus() == FlightStatus.CANCELLED) {
            throw new AppException("This flight was cancelled, so there is no boarding pass.");
        }
        var f = r.getFlight();
        String gate = "G" + (1 + Math.floorMod(f.getFlightId(), 12));
        String qr = "AEROLINE|" + r.getReservationId() + "|" + f.getFlightNumber() + "|"
                + r.getSeat().getSeatNumber() + "|" + r.getTraveler().passport();
        return new BoardingPass(r.getReservationId(), r.getTraveler().name(), r.getTraveler().passport(),
                f.getFlightNumber(), f.getAirline().getName(), f.getDepartureAirport().getAirportCode(),
                f.getDepartureAirport().getCity(), f.getArrivalAirport().getAirportCode(),
                f.getArrivalAirport().getCity(), f.getDepartureDateTime(), f.getArrivalDateTime(),
                r.getSeat().getSeatNumber(), r.getSeat().getSeatClass().toString(), gate,
                f.getDepartureDateTime().minusMinutes(BOARDING_MINUTES_BEFORE), qr);
    }
}
