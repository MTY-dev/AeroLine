package persistence;

import model.Airport;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Class diagram: AirportPersistenceHandler. */
public class AirportPersistenceHandler implements PersistenceHandler<Airport, String> {

    private static final String SELECT_BY_CODE = "SELECT * FROM airports WHERE airport_code = ?";
    private static final String SELECT_BY_CITY = "SELECT * FROM airports WHERE city = ?";

    @Override
    public void save(Airport a) {
        Rows.update("INSERT INTO airports (airport_code, name, city, country) VALUES (?,?,?,?)",
                a.getAirportCode(), a.getName(), a.getCity(), a.getCountry());
    }

    @Override
    public void update(Airport a) {
        Rows.update("UPDATE airports SET name = ?, city = ?, country = ? WHERE airport_code = ?",
                a.getName(), a.getCity(), a.getCountry(), a.getAirportCode());
    }

    @Override
    public void delete(String code) {
        Rows.update("DELETE FROM airports WHERE airport_code = ?", code);
    }

    @Override
    public Airport findById(String code) {
        return Rows.one(SELECT_BY_CODE, AirportPersistenceHandler::map, code);
    }

    public List<Airport> findByCity(String city) {
        return Rows.query(SELECT_BY_CITY, AirportPersistenceHandler::map, city);
    }

    @Override
    public List<Airport> findAll() {
        return Rows.query("SELECT * FROM airports ORDER BY city", AirportPersistenceHandler::map);
    }

    private static Airport map(ResultSet rs) throws SQLException {
        return new Airport(rs.getString("airport_code"), rs.getString("name"), rs.getString("city"),
                rs.getString("country"));
    }
}
