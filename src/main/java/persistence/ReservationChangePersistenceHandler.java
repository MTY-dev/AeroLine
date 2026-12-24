package persistence;

import model.ReservationChange;
import model.enums.ChangeType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Class diagram: ReservationChangePersistenceHandler. Changes are append-only. */
public class ReservationChangePersistenceHandler implements PersistenceHandler<ReservationChange, Integer> {

    private static final String SELECT_BY_ID = "SELECT * FROM reservation_changes WHERE change_id = ?";
    private static final String SELECT_BY_RESERVATION =
            "SELECT * FROM reservation_changes WHERE reservation_id = ? ORDER BY change_date, change_id";

    @Override
    public void save(ReservationChange c) {
        c.assignId(Rows.insertReturningKey("INSERT INTO reservation_changes (reservation_id, change_type, old_seat, "
                        + "new_seat, old_flight_number, new_flight_number, fare_difference) VALUES (?,?,?,?,?,?,?)",
                c.getReservationId(), c.getChangeType().name(), c.getOldSeatNumber(), c.getNewSeatNumber(),
                c.getOldFlightNumber(), c.getNewFlightNumber(), c.getFareDifference()));
    }

    @Override
    public void update(ReservationChange c) {
        throw new UnsupportedOperationException("Reservation changes cannot be edited.");
    }

    @Override
    public void delete(Integer id) {
        throw new UnsupportedOperationException("Reservation changes cannot be deleted.");
    }

    @Override
    public ReservationChange findById(Integer id) {
        return Rows.one(SELECT_BY_ID, ReservationChangePersistenceHandler::map, id);
    }

    @Override
    public List<ReservationChange> findAll() {
        return Rows.query("SELECT * FROM reservation_changes ORDER BY change_date DESC",
                ReservationChangePersistenceHandler::map);
    }

    public List<ReservationChange> findByReservation(String reservationId) {
        return Rows.query(SELECT_BY_RESERVATION, ReservationChangePersistenceHandler::map, reservationId);
    }

    private static ReservationChange map(ResultSet rs) throws SQLException {
        return new ReservationChange(rs.getInt("change_id"), rs.getString("reservation_id"),
                ChangeType.valueOf(rs.getString("change_type")), rs.getString("old_seat"), rs.getString("new_seat"),
                rs.getString("old_flight_number"), rs.getString("new_flight_number"),
                rs.getDouble("fare_difference"), Rows.dateTime(rs, "change_date"));
    }
}
