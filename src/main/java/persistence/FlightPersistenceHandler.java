package persistence;

import model.Airline;
import model.Airport;
import model.DayFare;
import model.Flight;
import model.Seat;
import model.enums.FlightStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/** Class diagram: FlightPersistenceHandler. */
public class FlightPersistenceHandler implements PersistenceHandler<Flight, Integer> {

    /** Flight columns with airline, both airports and the flat discount for the travel date. Shared with reservations. */
    static final String FLIGHT_COLUMNS = """
            f.flight_id, f.flight_number, f.airline_id, f.departure_airport, f.arrival_airport,
            f.departure_datetime, f.arrival_datetime, f.fare AS f_fare, f.total_seats, f.available_seats,
            f.status AS f_status, f.last_status_update,
            al.name AS airline_name, al.code AS airline_code,
            dep.name AS dep_name, dep.city AS dep_city, dep.country AS dep_country,
            arr.name AS arr_name, arr.city AS arr_city, arr.country AS arr_country,
            (SELECT COALESCE(MAX(fd.percent), 0) FROM flat_discounts fd WHERE fd.active = TRUE
               AND DATE(f.departure_datetime) BETWEEN fd.date_from AND fd.date_to) AS flat_percent
            """;
    static final String FLIGHT_JOINS = """
            JOIN airlines al ON al.airline_id = f.airline_id
            JOIN airports dep ON dep.airport_code = f.departure_airport
            JOIN airports arr ON arr.airport_code = f.arrival_airport
            """;
    private static final String SELECT = "SELECT " + FLIGHT_COLUMNS + " FROM flights f " + FLIGHT_JOINS;

    private static final String SELECT_BY_ID = SELECT + "WHERE f.flight_id = ?";
    private static final String SELECT_BY_NUMBER = SELECT + "WHERE f.flight_number = ? AND DATE(f.departure_datetime) = ?";
    private static final String SEARCH = SELECT + "WHERE f.departure_airport = ? AND f.arrival_airport = ? "
            + "AND DATE(f.departure_datetime) = ? AND f.status <> 'CANCELLED' ORDER BY f.departure_datetime";
    private static final String UPDATE_STATUS =
            "UPDATE flights SET status = ?, last_status_update = NOW() WHERE flight_id = ?";

    private final SeatPersistenceHandler seatPersistence = new SeatPersistenceHandler();

    /** SD9 3.1.5 save(flight): the flight row and all its seats. Must run inside a transaction. */
    @Override
    public void save(Flight f) {
        int id = Rows.insertReturningKey(
                "INSERT INTO flights (flight_number, airline_id, departure_airport, arrival_airport, "
                        + "departure_datetime, arrival_datetime, fare, total_seats, available_seats, status) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?)",
                f.getFlightNumber(), f.getAirline().getAirlineId(), f.getDepartureAirport().getAirportCode(),
                f.getArrivalAirport().getAirportCode(), f.getDepartureDateTime(), f.getArrivalDateTime(),
                f.getFare(), f.getTotalSeats(), f.getAvailableSeatCount(), f.getStatus().name());
        f.assignId(id);
        for (Seat s : f.getSeats()) {
            s.assignIds(0, id);
        }
        seatPersistence.saveAll(f.getSeats());
    }

    /** Route, times and fare. */
    @Override
    public void update(Flight f) {
        Rows.update("UPDATE flights SET departure_airport = ?, arrival_airport = ?, departure_datetime = ?, "
                        + "arrival_datetime = ?, fare = ? WHERE flight_id = ?",
                f.getDepartureAirport().getAirportCode(), f.getArrivalAirport().getAirportCode(),
                f.getDepartureDateTime(), f.getArrivalDateTime(), f.getFare(), f.getFlightId());
    }

    @Override
    public void delete(Integer id) {
        Rows.update("DELETE FROM flights WHERE flight_id = ?", id);
    }

    @Override
    public Flight findById(Integer id) {
        return Rows.one(SELECT_BY_ID, FlightPersistenceHandler::map, id);
    }

    public Flight findByIdForUpdate(int id) {
        return Rows.one(SELECT_BY_ID + " FOR UPDATE", FlightPersistenceHandler::map, id);
    }

    @Override
    public List<Flight> findAll() {
        return Rows.query(SELECT + "ORDER BY f.departure_datetime", FlightPersistenceHandler::map);
    }

    public List<Flight> findByAirline(int airlineId) {
        return Rows.query(SELECT + "WHERE f.airline_id = ? ORDER BY f.departure_datetime",
                FlightPersistenceHandler::map, airlineId);
    }

    /** SD1 2.1.2: flights on the route and date that are not cancelled. */
    public List<Flight> search(String from, String to, LocalDate date) {
        return Rows.query(SEARCH, FlightPersistenceHandler::map, from, to, date);
    }

    /** SD1 3.1.1, SD2 2.1.1, SD9 3.1.2, SD11 2.1.2: the flight with this number on this date, or null. */
    public Flight findByNumber(String no, LocalDate date) {
        return Rows.one(SELECT_BY_NUMBER, FlightPersistenceHandler::map, no, date);
    }

    public void updateAvailableSeats(int flightId, int count) {
        Rows.update("UPDATE flights SET available_seats = ? WHERE flight_id = ?", count, flightId);
    }

    public void updateStatus(int flightId, FlightStatus status) {
        Rows.update(UPDATE_STATUS, status.name(), flightId);
    }

    /** Recounts from the seats table after seats were reserved, released or held. */
    public void refreshAvailableSeats(int flightId) {
        updateAvailableSeats(flightId, seatPersistence.countAvailable(flightId));
    }

    public int countReservations(int flightId) {
        return Rows.count("SELECT COUNT(*) FROM reservations WHERE flight_id = ?", flightId);
    }

    /** Same route, scheduled, not dearer, within 3 days (used for disruption offers and flight changes). */
    public List<Flight> findAlternatives(Flight original) {
        return Rows.query(SELECT + "WHERE f.departure_airport = ? AND f.arrival_airport = ? AND f.flight_id <> ? "
                        + "AND f.status = 'SCHEDULED' AND f.fare <= ? AND f.available_seats > 0 "
                        + "AND f.departure_datetime > NOW() "
                        + "AND f.departure_datetime BETWEEN DATE_SUB(?, INTERVAL 3 DAY) AND DATE_ADD(?, INTERVAL 3 DAY) "
                        + "ORDER BY f.departure_datetime",
                FlightPersistenceHandler::map, original.getDepartureAirport().getAirportCode(),
                original.getArrivalAirport().getAirportCode(), original.getFlightId(), original.getFare(),
                original.getDepartureDateTime(), original.getDepartureDateTime());
    }

    /** Other open flights on the route (passenger "change flight" option). */
    public List<Flight> findOpenOnRoute(String from, String to) {
        return Rows.query(SELECT + "WHERE f.departure_airport = ? AND f.arrival_airport = ? "
                        + "AND f.status IN ('SCHEDULED','DELAYED') AND f.departure_datetime > NOW() "
                        + "ORDER BY f.departure_datetime",
                FlightPersistenceHandler::map, from, to);
    }

    /** Cheapest fare per day on a route (Flexible dates screen). */
    public List<DayFare> cheapestPerDay(String from, String to, LocalDate start, LocalDate end) {
        return Rows.query("SELECT DATE(departure_datetime) AS day, MIN(fare) AS cheapest FROM flights "
                        + "WHERE departure_airport = ? AND arrival_airport = ? "
                        + "AND DATE(departure_datetime) BETWEEN ? AND ? AND status IN ('SCHEDULED','DELAYED') "
                        + "AND available_seats > 0 AND departure_datetime > NOW() GROUP BY day ORDER BY day",
                rs -> new DayFare(Rows.date(rs, "day"), rs.getDouble("cheapest")), from, to, start, end);
    }

    static Flight map(ResultSet rs) throws SQLException {
        Airline airline = new Airline(rs.getInt("airline_id"), rs.getString("airline_name"),
                rs.getString("airline_code"));
        Airport dep = new Airport(rs.getString("departure_airport"), rs.getString("dep_name"),
                rs.getString("dep_city"), rs.getString("dep_country"));
        Airport arr = new Airport(rs.getString("arrival_airport"), rs.getString("arr_name"),
                rs.getString("arr_city"), rs.getString("arr_country"));
        return new Flight(rs.getInt("flight_id"), rs.getString("flight_number"), airline, dep, arr,
                Rows.dateTime(rs, "departure_datetime"), Rows.dateTime(rs, "arrival_datetime"),
                rs.getDouble("f_fare"), rs.getInt("total_seats"), rs.getInt("available_seats"),
                FlightStatus.valueOf(rs.getString("f_status")), Rows.dateTime(rs, "last_status_update"),
                rs.getDouble("flat_percent"));
    }
}
