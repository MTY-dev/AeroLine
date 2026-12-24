package persistence;

import model.Admin;
import model.Airline;
import model.FlightOperationManager;
import model.Passenger;
import model.User;
import model.enums.AccountStatus;
import model.enums.UserRole;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * Class diagram: UserPersistenceHandler. Saves and loads every kind of account:
 * the users row plus the passengers or flight_operation_managers row (polymorphic save).
 */
public class UserPersistenceHandler implements PersistenceHandler<User, String> {

    private static final String SELECT = """
            SELECT u.*, p.passport_number, p.cnic AS p_cnic, p.date_of_birth AS p_dob,
                   m.airline_id, m.cnic AS m_cnic, m.date_of_birth AS m_dob, a.name AS airline_name, a.code AS airline_code
            FROM users u
            LEFT JOIN passengers p ON p.passenger_id = u.user_id
            LEFT JOIN flight_operation_managers m ON m.manager_id = u.user_id
            LEFT JOIN airlines a ON a.airline_id = m.airline_id
            """;
    private static final String SELECT_BY_ID = SELECT + "WHERE u.user_id = ?";
    private static final String SELECT_BY_EMAIL = SELECT + "WHERE u.email = ? OR u.username = ?";
    private static final String EXISTS = "SELECT COUNT(*) FROM users WHERE (email = ? OR "
            + "REPLACE(REPLACE(phone, '-', ''), ' ', '') = ?) AND user_id <> ?";
    private static final String SELECT_BY_ROLE = SELECT + "WHERE u.role = ? ORDER BY u.user_id";

    /** Inserts the account. The id must already be assigned (IDGenerator, inside the transaction). */
    @Override
    public void save(User u) {
        Rows.update("INSERT INTO users (user_id, username, name, email, phone, password_hash, role, status) "
                        + "VALUES (?,?,?,?,?,?,?,?)",
                u.getUserId(), u.getUsername(), u.getName(), u.getEmail(), u.getPhoneNumber(), u.getPassword(),
                u.getUserRole().name(), u.getStatus().name());
        if (u instanceof Passenger p) {
            Rows.update("INSERT INTO passengers (passenger_id, passport_number, cnic, date_of_birth) VALUES (?,?,?,?)",
                    p.getUserId(), p.getPassportNumber(), p.getCnic(), p.getDateOfBirth());
        } else if (u instanceof FlightOperationManager m) {
            Rows.update("INSERT INTO flight_operation_managers (manager_id, airline_id, date_of_birth, cnic) "
                            + "VALUES (?,?,?,?)",
                    m.getUserId(), m.getAirline().getAirlineId(), m.getDateOfBirth(), m.getCnic());
        }
    }

    @Override
    public void update(User u) {
        Rows.update("UPDATE users SET username = ?, name = ?, email = ?, phone = ? WHERE user_id = ?",
                u.getUsername(), u.getName(), u.getEmail(), u.getPhoneNumber(), u.getUserId());
        if (u instanceof Passenger p) {
            Rows.update("UPDATE passengers SET passport_number = ?, cnic = ?, date_of_birth = ? WHERE passenger_id = ?",
                    p.getPassportNumber(), p.getCnic(), p.getDateOfBirth(), p.getUserId());
        } else if (u instanceof FlightOperationManager m) {
            Rows.update("UPDATE flight_operation_managers SET airline_id = ?, date_of_birth = ?, cnic = ? "
                            + "WHERE manager_id = ?",
                    m.getAirline().getAirlineId(), m.getDateOfBirth(), m.getCnic(), m.getUserId());
        }
    }

    public void updatePassword(User u) {
        Rows.update("UPDATE users SET password_hash = ? WHERE user_id = ?", u.getPassword(), u.getUserId());
    }

    public void updateStatus(User u) {
        Rows.update("UPDATE users SET status = ? WHERE user_id = ?", u.getStatus().name(), u.getUserId());
    }

    /** Child rows (passenger/manager, wallet) are removed by ON DELETE CASCADE. */
    @Override
    public void delete(String id) {
        Rows.update("DELETE FROM users WHERE user_id = ?", id);
    }

    @Override
    public User findById(String id) {
        return Rows.one(SELECT_BY_ID, UserPersistenceHandler::map, id);
    }

    /** Login lookup: the email, or the username for the Admin. */
    public User findByEmail(String email) {
        return Rows.one(SELECT_BY_EMAIL, UserPersistenceHandler::map, email, email);
    }

    /** SD8 3.1.2. Dashes and spaces in phone numbers are ignored. exceptUserId skips the account being edited. */
    public boolean existsByEmailOrPhone(String email, String phone, String exceptUserId) {
        return Rows.count(EXISTS, email, phone, exceptUserId == null ? "" : exceptUserId) > 0;
    }

    public boolean existsByEmailOrPhone(String email, String phone) {
        return existsByEmailOrPhone(email, phone, null);
    }

    public boolean usernameTaken(String username, String exceptUserId) {
        return Rows.count("SELECT COUNT(*) FROM users WHERE username = ? AND user_id <> ?", username,
                exceptUserId == null ? "" : exceptUserId) > 0;
    }

    public boolean passportTaken(String passport, String exceptUserId) {
        return Rows.count("SELECT COUNT(*) FROM passengers WHERE passport_number = ? AND passenger_id <> ?",
                passport, exceptUserId == null ? "" : exceptUserId) > 0;
    }

    public boolean passengerCnicTaken(String cnic, String exceptUserId) {
        return Rows.count("SELECT COUNT(*) FROM passengers WHERE cnic = ? AND passenger_id <> ?",
                cnic, exceptUserId == null ? "" : exceptUserId) > 0;
    }

    public boolean managerCnicTaken(String cnic, String exceptUserId) {
        return Rows.count("SELECT COUNT(*) FROM flight_operation_managers WHERE cnic = ? AND manager_id <> ?",
                cnic, exceptUserId == null ? "" : exceptUserId) > 0;
    }

    public List<User> findByRole(String role) {
        return Rows.query(SELECT_BY_ROLE, UserPersistenceHandler::map, role);
    }

    @Override
    public List<User> findAll() {
        return Rows.query(SELECT + "ORDER BY u.role, u.user_id", UserPersistenceHandler::map);
    }

    /** Accounts screen filter: role, status and free text (id, name, email, username). */
    public List<User> search(UserRole role, AccountStatus status, String text) {
        String r = role == null ? null : role.name();
        String s = status == null ? null : status.name();
        String like = text == null || text.isBlank() ? null : "%" + text.trim() + "%";
        return Rows.query(SELECT + "WHERE (? IS NULL OR u.role = ?) AND (? IS NULL OR u.status = ?) "
                        + "AND (? IS NULL OR u.user_id LIKE ? OR u.name LIKE ? OR u.email LIKE ? OR u.username LIKE ?) "
                        + "ORDER BY u.role, u.user_id",
                UserPersistenceHandler::map, r, r, s, s, like, like, like, like, like);
    }

    public int countActiveReservations(String passengerId) {
        return Rows.count("SELECT COUNT(*) FROM reservations WHERE passenger_id = ? "
                + "AND status IN ('PENDING','CONFIRMED','MODIFIED')", passengerId);
    }

    public List<String> activeManagerIdsForAirline(int airlineId) {
        return Rows.query("SELECT m.manager_id FROM flight_operation_managers m JOIN users u ON u.user_id = m.manager_id "
                + "WHERE m.airline_id = ? AND u.status = 'ACTIVE'", rs -> rs.getString(1), airlineId);
    }

    public List<String> activeAdminIds() {
        return Rows.query("SELECT user_id FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'",
                rs -> rs.getString(1));
    }

    private static User map(ResultSet rs) throws SQLException {
        String id = rs.getString("user_id");
        AccountStatus status = AccountStatus.valueOf(rs.getString("status"));
        String hash = rs.getString("password_hash");
        User u = switch (UserRole.valueOf(rs.getString("role"))) {
            case PASSENGER -> new Passenger(id, rs.getString("name"), rs.getString("email"), rs.getString("phone"),
                    hash, status, rs.getString("passport_number"), rs.getString("p_cnic"), Rows.date(rs, "p_dob"));
            case MANAGER -> new FlightOperationManager(id, rs.getString("name"), rs.getString("email"),
                    rs.getString("phone"), hash, status,
                    new Airline(rs.getInt("airline_id"), rs.getString("airline_name"), rs.getString("airline_code")),
                    rs.getString("m_cnic"), Rows.date(rs, "m_dob"));
            case ADMIN -> new Admin(id, rs.getString("username"), hash, status);
        };
        u.setUsername(rs.getString("username"));
        u.setCreatedAt(Rows.dateTime(rs, "created_at"));
        return u;
    }
}
