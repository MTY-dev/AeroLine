package model.enums;

public enum SeatStatus {
    AVAILABLE, HELD, BOOKED;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}