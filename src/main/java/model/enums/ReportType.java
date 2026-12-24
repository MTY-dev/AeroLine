package model.enums;

public enum ReportType {
    OCCUPANCY, REVENUE, BUSIEST_AIRPORTS;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}