package model;

import model.enums.ComplaintStatus;

import java.time.LocalDateTime;

public record Complaint(
        String complaintId,
        String passengerId,
        String passengerName,
        int airlineId,
        String airlineName,
        String subject,
        String message,
        ComplaintStatus status,
        String response,
        LocalDateTime createdAt,
        String resolvedBy,
        LocalDateTime resolvedAt
) {

    public boolean isOpen() {
        return status == ComplaintStatus.OPEN;
    }
}