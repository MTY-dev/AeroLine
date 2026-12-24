package model.enums;

public enum ChangeType {
    SEAT, FLIGHT, DISRUPTION;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}