package model;

import model.enums.FlightStatus;

import java.time.LocalDateTime;

/** Class diagram: FlightHistory. Created by Flight.changeStatus and Flight.reschedule (GRASP Creator). */
public class FlightHistory {

    private int logId;
    private final FlightStatus oldStatus;
    private final FlightStatus newStatus;
    private final LocalDateTime changeDate;

    // Not in the class diagram: which flight and who made the change (columns of flight_history).
    private final int flightId;
    private String changedBy;

    public FlightHistory(int logId, int flightId, FlightStatus oldStatus, FlightStatus newStatus,
                         LocalDateTime changeDate, String changedBy) {
        this.logId = logId;
        this.flightId = flightId;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.changeDate = changeDate;
        this.changedBy = changedBy;
    }

    /** True for a schedule change that kept the status (Flight.reschedule). */
    public boolean isReschedule() {
        return oldStatus == newStatus;
    }

    public void recordChangedBy(String userId) { this.changedBy = userId; }
    public void assignId(int logId) { this.logId = logId; }

    public int getLogId() { return logId; }
    public int getFlightId() { return flightId; }
    public FlightStatus getOldStatus() { return oldStatus; }
    public FlightStatus getNewStatus() { return newStatus; }
    public LocalDateTime getChangeDate() { return changeDate; }
    public String getChangedBy() { return changedBy; }
}
