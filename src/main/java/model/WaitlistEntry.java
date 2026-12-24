package model;

import model.enums.WaitlistStatus;

import java.time.LocalDateTime;

public record WaitlistEntry(
        String waitlistId,
        String passengerId,
        int flightId,
        LocalDateTime joinDate,
        int queuePosition,
        WaitlistStatus status,
        String reservationId,
        String flightNumber,
        LocalDateTime departureDateTime
) {

    public WaitlistEntry markBooked(String newReservationId) {
        return with(WaitlistStatus.BOOKED, newReservationId);
    }

    public WaitlistEntry markSkipped() {
        return with(WaitlistStatus.SKIPPED, reservationId);
    }

    public WaitlistEntry markExpired() {
        return with(WaitlistStatus.EXPIRED, reservationId);
    }

    public WaitlistEntry cancel() {
        return with(WaitlistStatus.CANCELLED, reservationId);
    }

    private WaitlistEntry with(
            WaitlistStatus newStatus,
            String newReservationId
    ) {
        return new WaitlistEntry(
                waitlistId,
                passengerId,
                flightId,
                joinDate,
                queuePosition,
                newStatus,
                newReservationId,
                flightNumber,
                departureDateTime
        );
    }
}