package model;

import model.enums.FlightStatus;
import model.enums.ReservationStatus;
import util.Money;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Tiered cancellation fees and the modification window (business rules from the use cases).
 * Used by Reservation.cancel, isEligibleForCancellation and isEligibleForChange.
 */
public final class CancellationPolicy {

    private static final int NO_CANCEL_HOURS = 2;
    private static final int MODIFY_CLOSE_HOURS = 6;
    private static final int TIER_1_HOURS = 72;   // more than 72 h before departure: 10 %
    private static final int TIER_2_HOURS = 24;   // 24 h to 72 h: 30 %, below 24 h: 60 %

    public record Quote(boolean allowed, int percent, double fee, double refund, String message) {
    }

    private CancellationPolicy() {
    }

    public static Quote quote(Reservation r, LocalDateTime now) {
        if (r.getStatus() == ReservationStatus.CANCELLED) {
            return denied("This reservation is already cancelled.");
        }
        FlightStatus flightStatus = r.getFlight().getStatus();
        if (flightStatus == FlightStatus.DEPARTED || flightStatus == FlightStatus.ARRIVED) {
            return denied("The flight has already departed, so the reservation cannot be cancelled.");
        }
        double paid = r.isPaid() ? r.getFinalAmount() : 0;
        if (flightStatus == FlightStatus.CANCELLED) {
            return new Quote(true, 0, 0, paid, "The airline cancelled this flight. You get a full refund.");
        }
        if (!r.isPaid()) {
            return new Quote(true, 0, 0, 0, "This reservation is unpaid, so there is no fee and no refund.");
        }
        long minutes = Duration.between(now, r.getFlight().getDepartureDateTime()).toMinutes();
        if (minutes < NO_CANCEL_HOURS * 60L) {
            return denied("Cancellation closes " + NO_CANCEL_HOURS + " hours before departure.");
        }
        int percent = minutes > TIER_1_HOURS * 60L ? 10 : (minutes >= TIER_2_HOURS * 60L ? 30 : 60);
        double fee = Money.round2(paid * percent / 100.0);
        return new Quote(true, percent, fee, Money.round2(paid - fee),
                "A cancellation fee of " + percent + "% (" + Money.format(fee) + ") applies.");
    }

    /** Only paid reservations on an open flight, until 6 hours before departure. */
    public static boolean canModify(Reservation r, LocalDateTime now) {
        FlightStatus s = r.getFlight().getStatus();
        boolean open = s == FlightStatus.SCHEDULED || s == FlightStatus.DELAYED;
        return r.isPaid() && open
                && Duration.between(now, r.getFlight().getDepartureDateTime()).toMinutes() >= MODIFY_CLOSE_HOURS * 60L;
    }

    private static Quote denied(String message) {
        return new Quote(false, 0, 0, 0, message);
    }
}
