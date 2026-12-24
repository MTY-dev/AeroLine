package model.enums;

public enum WaitlistStatus {
    ACTIVE, BOOKED, SKIPPED, EXPIRED, CANCELLED;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}