package persistence;

import model.FlightHistory;
import model.enums.FlightStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Class diagram: FlightHistoryPersistenceHandler. History is append-only. */
public class FlightHistoryPersistenceHandler implements PersistenceHandler<FlightHistory, Integer> {

    private static final String SELECT_BY_ID = "SELECT * FROM flight_history WHERE log_id = ?";
    private static final String SELECT_BY_FLIGHT =
            "SELECT * FROM flight_history WHERE flight_id = ? ORDER BY change_date DESC, log_id DESC";

    @Override
    public void save(FlightHistory h) {
        h.assignId(Rows.insertReturningKey(
                "INSERT INTO flight_history (flight_id, old_status, new_status, changed_by) VALUES (?,?,?,?)",
                h.getFlightId(), h.getOldStatus().name(), h.getNewStatus().name(), h.getChangedBy()));
    }

    @Override
    public void update(FlightHistory h) {
        throw new UnsupportedOperationException("Flight history cannot be edited.");
    }

    @Override
    public void delete(Integer id) {
        throw new UnsupportedOperationException("Flight history cannot be deleted.");
    }

    @Override
    public FlightHistory findById(Integer id) {
        return Rows.one(SELECT_BY_ID, FlightHistoryPersistenceHandler::map, id);
    }

    @Override
    public List<FlightHistory> findAll() {
        return Rows.query("SELECT * FROM flight_history ORDER BY change_date DESC",
                FlightHistoryPersistenceHandler::map);
    }

    public List<FlightHistory> findByFlight(int flightId) {
        return Rows.query(SELECT_BY_FLIGHT, FlightHistoryPersistenceHandler::map, flightId);
    }

    private static FlightHistory map(ResultSet rs) throws SQLException {
        return new FlightHistory(rs.getInt("log_id"), rs.getInt("flight_id"),
                FlightStatus.valueOf(rs.getString("old_status")), FlightStatus.valueOf(rs.getString("new_status")),
                Rows.dateTime(rs, "change_date"), rs.getString("changed_by"));
    }
}
