package persistence;

import model.WaitlistEntry;
import model.enums.WaitlistStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class WaitlistPersistenceHandler implements PersistenceHandler<WaitlistEntry, String> {

    private static final String SELECT =
            "SELECT w.*, f.flight_number, f.departure_datetime "
                    + "FROM waitlist_entries w "
                    + "JOIN flights f ON f.flight_id = w.flight_id ";

    @Override
    public void save(WaitlistEntry w) {
        Rows.update("INSERT INTO waitlist_entries "
                        + "(waitlist_id, passenger_id, flight_id, queue_position) "
                        + "VALUES (?,?,?,?)",
                w.waitlistId(),
                w.passengerId(),
                w.flightId(),
                w.queuePosition()
        );
    }

    /**
     * Writes the new status and the reservation made for the entry (if any).
     */
    @Override
    public void update(WaitlistEntry w) {
        Rows.update("UPDATE waitlist_entries SET status = ?, reservation_id = ? "
                        + "WHERE waitlist_id = ?",
                w.status().name(),
                w.reservationId(),
                w.waitlistId()
        );
    }

    @Override
    public void delete(String id) {
        Rows.update("DELETE FROM waitlist_entries WHERE waitlist_id = ?",
                id
        );
    }

    @Override
    public WaitlistEntry findById(String id)
            {
        return Rows.one(SELECT + "WHERE w.waitlist_id = ?",
                WaitlistPersistenceHandler::map,
                id
        );
    }

    @Override
    public List<WaitlistEntry> findAll() {
        return Rows.query(SELECT + "ORDER BY w.join_date DESC",
                WaitlistPersistenceHandler::map
        );
    }

    /**
     * First come, first served.
     * Locked so two cancellations cannot book the same entry.
     */
    public WaitlistEntry getNextActive(int flightId)
            {
        return Rows.one(SELECT
                        + "WHERE w.flight_id = ? AND w.status = 'ACTIVE' "
                        + "ORDER BY w.join_date, w.waitlist_id "
                        + "LIMIT 1 FOR UPDATE",
                WaitlistPersistenceHandler::map,
                flightId
        );
    }

    public boolean existsActive(String passengerId, int flightId)
            {
        return Rows.count("SELECT COUNT(*) FROM waitlist_entries "
                        + "WHERE passenger_id = ? AND flight_id = ? "
                        + "AND status = 'ACTIVE'",
                passengerId,
                flightId
        ) > 0;
    }

    public int countActive(int flightId) {
        return Rows.count("SELECT COUNT(*) FROM waitlist_entries "
                        + "WHERE flight_id = ? AND status = 'ACTIVE'",
                flightId
        );
    }

    /**
     * Current place in the queue (1 = next to be booked).
     */
    public int getPosition(WaitlistEntry entry) {
        return Rows.count("SELECT COUNT(*) FROM waitlist_entries "
                        + "WHERE flight_id = ? AND status = 'ACTIVE' "
                        + "AND (join_date < ? OR (join_date = ? AND waitlist_id <= ?))",
                entry.flightId(),
                entry.joinDate(),
                entry.joinDate(),
                entry.waitlistId()
        );
    }

    public List<WaitlistEntry> findByPassenger(String passengerId)
            {
        return Rows.query(SELECT + "WHERE w.passenger_id = ? ORDER BY w.join_date DESC",
                WaitlistPersistenceHandler::map,
                passengerId
        );
    }

    public List<WaitlistEntry> findActiveByFlight(int flightId)
            {
        return Rows.query(SELECT
                        + "WHERE w.flight_id = ? AND w.status = 'ACTIVE' "
                        + "ORDER BY w.join_date, w.waitlist_id "
                        + "FOR UPDATE",
                WaitlistPersistenceHandler::map,
                flightId
        );
    }

    public void expireAll(int flightId) {
        Rows.update("UPDATE waitlist_entries SET status = 'EXPIRED' "
                        + "WHERE flight_id = ? AND status = 'ACTIVE'",
                flightId
        );
    }

    private static WaitlistEntry map(ResultSet rs) throws SQLException {
        return new WaitlistEntry(
                rs.getString("waitlist_id"),
                rs.getString("passenger_id"),
                rs.getInt("flight_id"),
                Rows.dateTime(rs, "join_date"),
                rs.getInt("queue_position"),
                WaitlistStatus.valueOf(rs.getString("status")),
                rs.getString("reservation_id"),
                rs.getString("flight_number"),
                Rows.dateTime(rs, "departure_datetime")
        );
    }
}