package model;

import java.time.LocalDate;

/**
 * One cell of the flexible dates grid.
 */
public record DayFare(
        LocalDate date,
        double cheapest
) {
}