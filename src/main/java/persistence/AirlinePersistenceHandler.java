package persistence;

import model.Airline;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Class diagram: AirlinePersistenceHandler. */
public class AirlinePersistenceHandler implements PersistenceHandler<Airline, Integer> {

    private static final String SELECT_BY_ID = "SELECT * FROM airlines WHERE airline_id = ?";
    private static final String SELECT_BY_CODE = "SELECT * FROM airlines WHERE code = ?";

    @Override
    public void save(Airline a) {
        Rows.update("INSERT INTO airlines (name, code) VALUES (?,?)", a.getName(), a.getCode());
    }

    @Override
    public void update(Airline a) {
        Rows.update("UPDATE airlines SET name = ?, code = ? WHERE airline_id = ?", a.getName(), a.getCode(),
                a.getAirlineId());
    }

    @Override
    public void delete(Integer id) {
        Rows.update("DELETE FROM airlines WHERE airline_id = ?", id);
    }

    @Override
    public Airline findById(Integer id) {
        return Rows.one(SELECT_BY_ID, AirlinePersistenceHandler::map, id);
    }

    public Airline findByCode(String code) {
        return Rows.one(SELECT_BY_CODE, AirlinePersistenceHandler::map, code);
    }

    @Override
    public List<Airline> findAll() {
        return Rows.query("SELECT * FROM airlines ORDER BY name", AirlinePersistenceHandler::map);
    }

    private static Airline map(ResultSet rs) throws SQLException {
        return new Airline(rs.getInt("airline_id"), rs.getString("name"), rs.getString("code"));
    }
}
