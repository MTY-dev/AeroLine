package persistence;

import model.Seat;
import model.enums.SeatClass;
import model.enums.SeatStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Class diagram: SeatPersistenceHandler. */
public class SeatPersistenceHandler implements PersistenceHandler<Seat, Integer> {

    private static final String SELECT_BY_ID = "SELECT * FROM seats WHERE seat_id = ?";
    private static final String SELECT_BY_FLIGHT =
            "SELECT * FROM seats WHERE flight_id = ? ORDER BY CAST(seat_number AS UNSIGNED), seat_number";
    private static final String SELECT_AVAILABLE =
            "SELECT * FROM seats WHERE flight_id = ? AND status = 'AVAILABLE' "
                    + "ORDER BY CAST(seat_number AS UNSIGNED), seat_number";
    private static final String UPDATE_STATUS =
            "UPDATE seats SET status = ?, held_by = NULL, hold_expiry = NULL WHERE seat_id = ?";
    private static final String INSERT =
            "INSERT INTO seats (flight_id, seat_number, seat_class, extra_legroom, surcharge, status) "
                    + "VALUES (?,?,?,?,?,?)";

    @Override
    public void save(Seat s) {
        int id = Rows.insertReturningKey(INSERT, s.getFlightId(), s.getSeatNumber(), s.getSeatClass().name(),
                s.isExtraLegroom(), s.getSurcharge(), s.getStatus().name());
        s.assignIds(id, s.getFlightId());
    }

    /** SD9 3.1.5 (part of save(flight)): all seats of a new flight. */
    public void saveAll(List<Seat> seats) {
        for (Seat s : seats) {
            save(s);
        }
    }

    /** Writes status and hold together (used for the 10-minute hold). */
    @Override
    public void update(Seat s) {
        Rows.update("UPDATE seats SET status = ?, held_by = ?, hold_expiry = ? WHERE seat_id = ?",
                s.getStatus().name(), s.getHeldBy(), s.getHoldExpiry(), s.getSeatId());
    }

    /** After Seat.reserve() or Seat.release(): any hold is cleared. */
    public void updateStatus(int seatId, SeatStatus status) {
        Rows.update(UPDATE_STATUS, status.name(), seatId);
    }

    @Override
    public void delete(Integer id) {
        Rows.update("DELETE FROM seats WHERE seat_id = ?", id);
    }

    @Override
    public Seat findById(Integer id) {
        return Rows.one(SELECT_BY_ID, SeatPersistenceHandler::map, id);
    }

    /** Row lock: a second user waits here, then sees the seat is taken (no double booking). */
    public Seat findByIdForUpdate(int seatId) {
        return Rows.one(SELECT_BY_ID + " FOR UPDATE", SeatPersistenceHandler::map, seatId);
    }

    public Seat findByNumberForUpdate(int flightId, String seatNumber) {
        return Rows.one("SELECT * FROM seats WHERE flight_id = ? AND seat_number = ? FOR UPDATE",
                SeatPersistenceHandler::map, flightId, seatNumber);
    }

    @Override
    public List<Seat> findAll() {
        return Rows.query("SELECT * FROM seats ORDER BY flight_id, seat_id", SeatPersistenceHandler::map);
    }

    public List<Seat> findByFlight(int flightId) {
        return Rows.query(SELECT_BY_FLIGHT, SeatPersistenceHandler::map, flightId);
    }

    public List<Seat> findAvailableByFlight(int flightId) {
        return Rows.query(SELECT_AVAILABLE, SeatPersistenceHandler::map, flightId);
    }

    public int countAvailable(int flightId) {
        return Rows.count("SELECT COUNT(*) FROM seats WHERE flight_id = ? AND status = 'AVAILABLE'", flightId);
    }

    public List<Seat> findExpiredHolds() {
        return Rows.query("SELECT * FROM seats WHERE status = 'HELD' AND hold_expiry < NOW() FOR UPDATE",
                SeatPersistenceHandler::map);
    }

    public void deleteByFlight(int flightId) {
        Rows.update("DELETE FROM seats WHERE flight_id = ?", flightId);
    }

    static Seat map(ResultSet rs) throws SQLException {
        return new Seat(rs.getInt("seat_id"), rs.getInt("flight_id"), rs.getString("seat_number"),
                SeatClass.valueOf(rs.getString("seat_class")), rs.getBoolean("extra_legroom"),
                rs.getDouble("surcharge"), SeatStatus.valueOf(rs.getString("status")),
                rs.getString("held_by"), Rows.dateTime(rs, "hold_expiry"));
    }
}
