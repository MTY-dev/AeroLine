package util;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public final class DateTimeUtil {

    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");
    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");

    private DateTimeUtil() {
    }

    public static String date(LocalDate d) {
        return d == null ? "-" : DATE.format(d);
    }

    public static String date(LocalDateTime t) {
        return t == null ? "" : t.format(DATE);
    }

    public static String time(LocalDateTime t) {
        return t == null ? "-" : TIME.format(t);
    }

    public static String dateTime(LocalDateTime t) {
        return t == null ? "-" : DATE_TIME.format(t);
    }

    public static String duration(Duration d) {
        return d.toHours() + "h " + String.format("%02d", d.toMinutesPart()) + "m";
    }

    /** Input fields use the ISO form yyyy-MM-dd. */
    public static LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text == null ? "" : text.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(
                    "Enter the date as yyyy-MM-dd, for example 2026-12-01."
            );
        }
    }

    public static LocalTime parseTime(String text) {
        try {
            return LocalTime.parse(text == null ? "" : text.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(
                    "Enter the time as HH:mm, for example 14:30."
            );
        }
    }

    public static LocalDateTime parseDateTime(String date, String time) {
        return LocalDateTime.of(parseDate(date), parseTime(time));
    }

    /** Whole minutes left until a moment in the future, never negative. */
    public static long secondsUntil(LocalDateTime target) {
        return Math.max(0, Duration.between(LocalDateTime.now(), target).getSeconds());
    }
}