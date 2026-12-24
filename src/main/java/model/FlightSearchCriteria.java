package model;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Optional filters are null when not used.
 */
public record FlightSearchCriteria(
        String from,
        String to,
        LocalDate date,
        int passengers,
        Integer airlineId,
        Double maxPrice,
        LocalTime timeFrom,
        LocalTime timeTo
) {
}