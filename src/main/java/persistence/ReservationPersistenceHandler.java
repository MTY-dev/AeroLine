package persistence;

import model.Flight;
import model.Passenger;
import model.PromoCode;
import model.Reservation;
import model.Seat;
import model.TravelerDetails;
import model.enums.AccountStatus;
import model.enums.DiscountType;
import model.enums.ReservationStatus;
import model.enums.SeatClass;
import model.enums.SeatStatus;
import util.IDGenerator;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Class diagram: ReservationPersistenceHandler. Loads a reservation with its passenger, flight, seat and promo code. */
public class ReservationPersistenceHandler implements PersistenceHandler<Reservation, String> {

    private static final String SELECT = "SELECT r.*, " + FlightPersistenceHandler.FLIGHT_COLUMNS + """
            , s.seat_number, s.seat_class, s.extra_legroom, s.surcharge, s.status AS s_status, s.held_by, s.hold_expiry,
            u.name AS u_name, u.email AS u_email, u.phone AS u_phone, u.password_hash AS u_password,
            u.status AS u_status, pa.passport_number AS pa_passport, pa.cnic AS pa_cnic, pa.date_of_birth AS pa_dob,
            pc.discount_type, pc.discount_value, pc.valid_from, pc.valid_to, pc.usage_limit, pc.times_used,
            pc.active AS pc_active
            FROM reservations r
            JOIN flights f ON f.flight_id = r.flight_id
            """ + FlightPersistenceHandler.FLIGHT_JOINS + """
            JOIN seats s ON s.seat_id = r.seat_id
            JOIN users u ON u.user_id = r.passenger_id
            JOIN passengers pa ON pa.passenger_id = r.passenger_id
            LEFT JOIN promo_codes pc ON pc.code = r.promo_code
            """;
    private static final String ALIVE = "('PENDING','CONFIRMED','MODIFIED')";

    private static final String SELECT_BY_ID = SELECT + "WHERE r.reservation_id = ?";
    private static final String SELECT_BY_PASSENGER = SELECT + "WHERE r.passenger_id = ? ORDER BY f.departure_datetime";
    private static final String SELECT_BY_FLIGHT = SELECT + "WHERE r.flight_id = ? ORDER BY r.reservation_id";
    private static final String SELECT_EXPIRED =
            SELECT + "WHERE r.status = 'PENDING' AND r.payment_deadline < NOW() FOR UPDATE";
    private static final String PROMO_USED = "SELECT COUNT(*) FROM reservations WHERE passenger_id = ? "
            + "AND promo_code = ? AND status <> 'CANCELLED'";

    /** Gives the reservation its id and inserts it. Must run inside the caller's transaction. */
    @Override
    public void save(Reservation r) {
        r.assignId(IDGenerator.nextReservationId());
        TravelerDetails t = r.getTraveler();
        Rows.update("INSERT INTO reservations (reservation_id, passenger_id, flight_id, seat_id, reservation_date, fare, "
                        + "promo_code, discount_amount, final_amount, status, payment_deadline, is_self, traveler_name, "
                        + "traveler_passport, traveler_phone, traveler_email) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                r.getReservationId(), r.getPassenger().getUserId(), r.getFlight().getFlightId(),
                r.getSeat().getSeatId(), r.getReservationDate(), r.getFare(), promoCodeOf(r), r.getDiscountAmount(),
                r.getFinalAmount(), r.getStatus().name(), r.getPaymentDeadline(), t.self(), t.name(), t.passport(),
                t.phone(), t.email());
    }

    /** Writes every field the model can change (status, amounts, promo code, seat and flight after a change). */
    @Override
    public void update(Reservation r) {
        Rows.update("UPDATE reservations SET flight_id = ?, seat_id = ?, fare = ?, promo_code = ?, discount_amount = ?, "
                        + "final_amount = ?, status = ?, payment_deadline = ?, cancellation_date = ?, "
                        + "cancellation_fee = ? WHERE reservation_id = ?",
                r.getFlight().getFlightId(), r.getSeat().getSeatId(), r.getFare(), promoCodeOf(r),
                r.getDiscountAmount(), r.getFinalAmount(), r.getStatus().name(), r.getPaymentDeadline(),
                r.getCancellationDate(), r.getCancellationFee(), r.getReservationId());
    }

    @Override
    public void delete(String id) {
        Rows.update("DELETE FROM reservations WHERE reservation_id = ?", id);
    }

    @Override
    public Reservation findById(String id) {
        return Rows.one(SELECT_BY_ID, ReservationPersistenceHandler::map, id);
    }

    /** Locks the reservation, its flight and its seat until the transaction ends. */
    public Reservation findByIdForUpdate(String id) {
        return Rows.one(SELECT_BY_ID + " FOR UPDATE", ReservationPersistenceHandler::map, id);
    }

    @Override
    public List<Reservation> findAll() {
        return Rows.query(SELECT + "ORDER BY r.reservation_date DESC", ReservationPersistenceHandler::map);
    }

    /** SD10 1.1.1 */
    public List<Reservation> findByPassenger(String userId) {
        return Rows.query(SELECT_BY_PASSENGER, ReservationPersistenceHandler::map, userId);
    }

    public List<Reservation> findByFlight(int flightId) {
        return Rows.query(SELECT_BY_FLIGHT, ReservationPersistenceHandler::map, flightId);
    }

    /** Pending, Confirmed and Modified reservations of a flight (disruption, flight changes). */
    public List<Reservation> findActiveByFlight(int flightId) {
        return Rows.query(SELECT + "WHERE r.flight_id = ? AND r.status IN " + ALIVE + " ORDER BY r.reservation_id",
                ReservationPersistenceHandler::map, flightId);
    }

    public List<Reservation> findExpiredPending() {
        return Rows.query(SELECT_EXPIRED, ReservationPersistenceHandler::map);
    }

    /** SD6 2.1.7. A cancelled reservation does not count (its promo use was given back). */
    public boolean hasPassengerUsedPromo(String userId, String code) {
        return Rows.count(PROMO_USED, userId, code) > 0;
    }

    /** One active reservation per traveler per flight, whoever booked it. */
    public boolean travelerHasActive(int flightId, String passport) {
        return Rows.count("SELECT COUNT(*) FROM reservations WHERE flight_id = ? AND traveler_passport = ? "
                + "AND status IN " + ALIVE, flightId, passport) > 0;
    }

    private static String promoCodeOf(Reservation r) {
        return r.getPromoCode() == null ? null : r.getPromoCode().getCode();
    }

    private static Reservation map(ResultSet rs) throws SQLException {
        Flight flight = FlightPersistenceHandler.map(rs);
        Seat seat = new Seat(rs.getInt("seat_id"), rs.getInt("flight_id"), rs.getString("seat_number"),
                SeatClass.valueOf(rs.getString("seat_class")), rs.getBoolean("extra_legroom"),
                rs.getDouble("surcharge"), SeatStatus.valueOf(rs.getString("s_status")),
                rs.getString("held_by"), Rows.dateTime(rs, "hold_expiry"));
        Passenger passenger = new Passenger(rs.getString("passenger_id"), rs.getString("u_name"),
                rs.getString("u_email"), rs.getString("u_phone"), rs.getString("u_password"),
                AccountStatus.valueOf(rs.getString("u_status")), rs.getString("pa_passport"),
                rs.getString("pa_cnic"), Rows.date(rs, "pa_dob"));
        String code = rs.getString("promo_code");
        PromoCode promo = code == null || rs.getString("discount_type") == null ? null
                : new PromoCode(code, DiscountType.valueOf(rs.getString("discount_type")),
                rs.getDouble("discount_value"), Rows.date(rs, "valid_from"), Rows.date(rs, "valid_to"),
                rs.getInt("usage_limit"), rs.getInt("times_used"), rs.getBoolean("pc_active"));
        TravelerDetails traveler = new TravelerDetails(rs.getBoolean("is_self"), rs.getString("traveler_name"),
                rs.getString("traveler_passport"), rs.getString("traveler_phone"), rs.getString("traveler_email"));
        return new Reservation(rs.getString("reservation_id"), passenger, flight, seat, promo,
                Rows.dateTime(rs, "reservation_date"), rs.getDouble("fare"), rs.getDouble("discount_amount"),
                rs.getDouble("final_amount"), ReservationStatus.valueOf(rs.getString("status")),
                Rows.dateTime(rs, "payment_deadline"), Rows.date(rs, "cancellation_date"),
                rs.getDouble("cancellation_fee"), traveler);
    }
}
