package persistence;

import java.util.LinkedHashMap;
import java.util.Map;

/** Read-only counts and sums for the three dashboards (no entity, so it is not a PersistenceHandler). */
public class DashboardPersistenceHandler {

    /** role -> number of accounts. */
    public Map<String, Integer> usersByRole() {
        return grouped("SELECT role, COUNT(*) FROM users GROUP BY role");
    }

    public int count(String table) {
        return switch (table) {
            case "airlines", "airports", "flights", "reservations" -> Rows.count("SELECT COUNT(*) FROM " + table);
            default -> throw new IllegalArgumentException("Unknown table.");
        };
    }

    public int openComplaints(Integer airlineId) {
        return Rows.count("SELECT COUNT(*) FROM complaints WHERE status = 'OPEN' AND (? IS NULL OR airline_id = ?)",
                airlineId, airlineId);
    }

    /** status -> number of flights; airlineId null = all airlines. */
    public Map<String, Integer> flightsByStatus(Integer airlineId) {
        return grouped("SELECT status, COUNT(*) FROM flights WHERE (? IS NULL OR airline_id = ?) GROUP BY status",
                airlineId, airlineId);
    }

    public Map<String, Integer> reservationsByStatus(Integer airlineId) {
        return grouped("SELECT r.status, COUNT(*) FROM reservations r JOIN flights f ON f.flight_id = r.flight_id "
                + "WHERE (? IS NULL OR f.airline_id = ?) GROUP BY r.status", airlineId, airlineId);
    }

    /** Paid amounts plus cancellation fees kept, like the revenue report. */
    public double revenue(Integer airlineId) {
        Double v = Rows.one("SELECT COALESCE(SUM(CASE WHEN r.status IN ('CONFIRMED','MODIFIED') THEN r.final_amount "
                        + "WHEN r.status = 'CANCELLED' THEN r.cancellation_fee ELSE 0 END), 0) FROM reservations r "
                        + "JOIN flights f ON f.flight_id = r.flight_id WHERE (? IS NULL OR f.airline_id = ?)",
                rs -> rs.getDouble(1), airlineId, airlineId);
        return v == null ? 0 : v;
    }

    /** Average occupancy (%) of the flights that have not departed yet. */
    public double averageOccupancy(Integer airlineId) {
        Double v = Rows.one("SELECT COALESCE(AVG(100 * (total_seats - available_seats) / total_seats), 0) FROM flights "
                        + "WHERE status IN ('SCHEDULED','DELAYED') AND (? IS NULL OR airline_id = ?)",
                rs -> rs.getDouble(1), airlineId, airlineId);
        return v == null ? 0 : v;
    }

    public int activeWaitlistEntries(Integer airlineId) {
        return Rows.count("SELECT COUNT(*) FROM waitlist_entries w JOIN flights f ON f.flight_id = w.flight_id "
                + "WHERE w.status = 'ACTIVE' AND (? IS NULL OR f.airline_id = ?)", airlineId, airlineId);
    }

    private Map<String, Integer> grouped(String sql, Object... params) {
        Map<String, Integer> m = new LinkedHashMap<>();
        Rows.query(sql, rs -> {
            m.put(rs.getString(1), rs.getInt(2));
            return null;
        }, params);
        return m;
    }
}
