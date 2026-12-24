
package persistence;

import model.Complaint;
import model.enums.ComplaintStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class ComplaintPersistenceHandler implements PersistenceHandler<Complaint, String> {

    private static final String SELECT = """
            SELECT c.*, u.name AS passenger_name, a.name AS airline_name
            FROM complaints c
            JOIN users u ON u.user_id = c.passenger_id
            JOIN airlines a ON a.airline_id = c.airline_id
            """;

    @Override
    public void save(Complaint k) {
        Rows.update("INSERT INTO complaints (complaint_id, passenger_id, airline_id, subject, message) VALUES (?,?,?,?,?)",
                k.complaintId(), k.passengerId(), k.airlineId(), k.subject(), k.message());
    }

    @Override
    public void update(Complaint k) {
        Rows.update("UPDATE complaints SET status = ?, response = ?, resolved_by = ?, resolved_at = ? WHERE complaint_id = ?",
                k.status().name(), k.response(), k.resolvedBy(), k.resolvedAt(), k.complaintId());
    }

    /**
     * Admin or Manager resolves.
     * Returns false if somebody already resolved it.
     */
    public boolean resolve(
            String complaintId, String response, String resolvedBy)
            {
        return Rows.update("UPDATE complaints SET status = 'RESOLVED', response = ?, resolved_by = ?, resolved_at = NOW() "
                        + "WHERE complaint_id = ? AND status = 'OPEN'",
                response, resolvedBy, complaintId) == 1;
    }

    @Override
    public void delete(String id) {
        Rows.update("DELETE FROM complaints WHERE complaint_id = ?",
                id);
    }

    @Override
    public Complaint findById(String id) {
        return Rows.one(SELECT + "WHERE c.complaint_id = ?",
                ComplaintPersistenceHandler::map, id);
    }

    @Override
    public List<Complaint> findAll() {
        return Rows.query(SELECT + "ORDER BY c.created_at DESC",
                ComplaintPersistenceHandler::map);
    }

    /**
     * Open / Resolved tab.
     * airlineId = null for Admin (all airlines),
     * the manager's airline otherwise.
     */
    public List<Complaint> findByStatus(
            ComplaintStatus status, Integer airlineId)
            {
        return Rows.query(SELECT + "WHERE c.status = ? AND (? IS NULL OR c.airline_id = ?) ORDER BY c.created_at DESC",
                ComplaintPersistenceHandler::map, status.name(), airlineId, airlineId);
    }

    public List<Complaint> findByPassenger(String passengerId) {
        return Rows.query(SELECT + "WHERE c.passenger_id = ? ORDER BY c.created_at DESC",
                ComplaintPersistenceHandler::map, passengerId);
    }

    /**
     * Active managers of an airline, to notify them of a new complaint.
     */
    public List<String> managerIdsForAirline(int airlineId) {
        return Rows.query("SELECT m.manager_id AS user_id FROM flight_operation_managers m "
                        + "JOIN users u ON u.user_id = m.manager_id WHERE m.airline_id = ? AND u.status = 'ACTIVE'",
                rs -> rs.getString("user_id"),
                airlineId);
    }

    public List<String> adminIds() {
        return Rows.query("SELECT user_id FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'",
                rs -> rs.getString("user_id"));
    }

    private static Complaint map(ResultSet rs) throws SQLException {
        return new Complaint(
                rs.getString("complaint_id"),
                rs.getString("passenger_id"),
                rs.getString("passenger_name"),
                rs.getInt("airline_id"),
                rs.getString("airline_name"),
                rs.getString("subject"),
                rs.getString("message"),
                ComplaintStatus.valueOf(rs.getString("status")),
                rs.getString("response"),
                Rows.dateTime(rs, "created_at"),
                rs.getString("resolved_by"),
                Rows.dateTime(rs, "resolved_at")
        );
    }
}
