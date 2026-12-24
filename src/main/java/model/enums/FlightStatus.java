package model.enums;

public enum FlightStatus {
    SCHEDULED, DELAYED, CANCELLED, DEPARTED, ARRIVED;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}