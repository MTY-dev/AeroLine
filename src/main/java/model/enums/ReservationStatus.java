package model.enums;

public enum ReservationStatus {
    PENDING, CONFIRMED, MODIFIED, CANCELLED;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}