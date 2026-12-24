package model;

import java.time.LocalDateTime;

/** What the manager enters on the flight form (SD9 3: enterFlightDetails(details)). Not in the class diagram. */
public record FlightDetails(String from, String to, LocalDateTime departure, LocalDateTime arrival, double fare,
                           int totalSeats) {
}
