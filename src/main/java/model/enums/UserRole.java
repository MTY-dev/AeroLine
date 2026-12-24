package model.enums;

public enum UserRole {
    PASSENGER, ADMIN, MANAGER;

    @Override
    public String toString() {
        return switch (this) {
            case PASSENGER -> "Passenger";
            case ADMIN -> "Admin";
            case MANAGER -> "Flight Operation Manager";
        };
    }
}