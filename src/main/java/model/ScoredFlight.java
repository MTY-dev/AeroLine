package model;

/**
 * One row of the compare screen.
 * reason is filled only for the best flight.
 */
public record ScoredFlight(
        FlightOffer offer,
        double score,
        boolean best,
        String reason
) {
}