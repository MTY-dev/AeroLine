package persistence;

import model.PromoCode;
import model.enums.DiscountType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Class diagram: PromoCodePersistenceHandler. */
public class PromoCodePersistenceHandler implements PersistenceHandler<PromoCode, String> {

    private static final String SELECT_BY_CODE = "SELECT * FROM promo_codes WHERE code = ?";
    private static final String INCREMENT_USAGE =
            "UPDATE promo_codes SET times_used = times_used + 1 WHERE code = ? AND times_used < usage_limit";

    @Override
    public void save(PromoCode p) {
        Rows.update("INSERT INTO promo_codes (code, discount_type, discount_value, valid_from, valid_to, usage_limit, "
                        + "times_used, active) VALUES (?,?,?,?,?,?,?,?)",
                p.getCode(), p.getDiscountType().name(), p.getDiscountValue(), p.getValidFrom(), p.getValidTo(),
                p.getUsageLimit(), p.getTimesUsed(), p.isActive());
    }

    @Override
    public void update(PromoCode p) {
        Rows.update("UPDATE promo_codes SET discount_type = ?, discount_value = ?, valid_from = ?, valid_to = ?, "
                        + "usage_limit = ?, active = ? WHERE code = ?",
                p.getDiscountType().name(), p.getDiscountValue(), p.getValidFrom(), p.getValidTo(),
                p.getUsageLimit(), p.isActive(), p.getCode());
    }

    /** Only codes that were never used can be deleted (the others are kept for the reservations that used them). */
    @Override
    public void delete(String code) {
        Rows.update("DELETE FROM promo_codes WHERE code = ? AND times_used = 0", code);
    }

    @Override
    public PromoCode findById(String code) {
        return findByCode(code);
    }

    /** SD6 2.1.1 */
    public PromoCode findByCode(String code) {
        return Rows.one(SELECT_BY_CODE, PromoCodePersistenceHandler::map, code);
    }

    public PromoCode findByCodeForUpdate(String code) {
        return Rows.one(SELECT_BY_CODE + " FOR UPDATE", PromoCodePersistenceHandler::map, code);
    }

    @Override
    public List<PromoCode> findAll() {
        return Rows.query("SELECT * FROM promo_codes ORDER BY valid_to DESC", PromoCodePersistenceHandler::map);
    }

    /** SD6 3.1.3 saved: false when the limit was reached in the meantime. */
    public boolean incrementTimesUsed(String code) {
        return Rows.update(INCREMENT_USAGE, code) == 1;
    }

    /** A cancelled reservation gives its use back. */
    public void decrementTimesUsed(String code) {
        Rows.update("UPDATE promo_codes SET times_used = times_used - 1 WHERE code = ? AND times_used > 0", code);
    }

    private static PromoCode map(ResultSet rs) throws SQLException {
        return new PromoCode(rs.getString("code"), DiscountType.valueOf(rs.getString("discount_type")),
                rs.getDouble("discount_value"), Rows.date(rs, "valid_from"), Rows.date(rs, "valid_to"),
                rs.getInt("usage_limit"), rs.getInt("times_used"), rs.getBoolean("active"));
    }
}
