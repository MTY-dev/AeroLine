package model.enums;

public enum ComplaintStatus {
    OPEN, RESOLVED;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}