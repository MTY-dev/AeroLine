
package persistence;

import model.FlatDiscount;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public class FlatDiscountPersistenceHandler implements PersistenceHandler<FlatDiscount, Integer> {

    @Override
    public void save(FlatDiscount d) {
        Rows.update("INSERT INTO flat_discounts (percent, date_from, date_to, created_by) VALUES (?,?,?,?)",
                d.percent(), d.dateFrom(), d.dateTo(), d.createdBy());
    }

    @Override
    public void update(FlatDiscount d) {
        Rows.update("UPDATE flat_discounts SET percent = ?, date_from = ?, date_to = ?, active = ? WHERE discount_id = ?",
                d.percent(), d.dateFrom(), d.dateTo(), d.active(), d.discountId());
    }

    @Override
    public void delete(Integer id) {
        Rows.update("DELETE FROM flat_discounts WHERE discount_id = ?",
                id);
    }

    @Override
    public FlatDiscount findById(Integer id) {
        return Rows.one("SELECT * FROM flat_discounts WHERE discount_id = ?",
                FlatDiscountPersistenceHandler::map, id);
    }

    @Override
    public List<FlatDiscount> findAll() {
        return Rows.query("SELECT * FROM flat_discounts ORDER BY date_from DESC",
                FlatDiscountPersistenceHandler::map);
    }

    /**
     * Best active discount percent for a travel date,
     * 0 when none applies.
     */
    public double bestPercentFor(LocalDate travelDate) {
        Double best = Rows.one(
                "SELECT MAX(percent) FROM flat_discounts WHERE active = TRUE AND ? BETWEEN date_from AND date_to",
                rs -> rs.getObject(1) == null ? 0.0 : rs.getDouble(1), travelDate);
        return best == null ? 0 : best;
    }

    private static FlatDiscount map(ResultSet rs) throws SQLException {
        return new FlatDiscount(
                rs.getInt("discount_id"),
                rs.getDouble("percent"),
                Rows.date(rs, "date_from"),
                Rows.date(rs, "date_to"),
                rs.getBoolean("active"),
                rs.getString("created_by")
        );
    }
}
