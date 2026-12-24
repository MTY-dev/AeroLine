package controller;

import model.FlatDiscount;
import model.PromoCode;
import model.User;
import model.enums.DiscountType;
import model.enums.UserRole;
import persistence.DataBaseConnection;
import persistence.FlatDiscountPersistenceHandler;
import persistence.PromoCodePersistenceHandler;
import services.PromoCodeGenerator;
import util.AppException;
import util.Session;

import java.time.LocalDate;
import java.util.List;

/** Admin: promo codes (used by SD6) and flat discounts. */
public class DiscountController {

    private static final double MAX_FLAT_PERCENT = 90;

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final PromoCodePersistenceHandler promos = new PromoCodePersistenceHandler();
    private final FlatDiscountPersistenceHandler flats = new FlatDiscountPersistenceHandler();

    public List<PromoCode> listPromoCodes() {
        Session.requireRole(UserRole.ADMIN);
        return promos.findAll();
    }

    public PromoCode createPromoCode(DiscountType type, double value, LocalDate from, LocalDate to, int usageLimit) {
        Session.requireRole(UserRole.ADMIN);
        validatePromo(type, value, from, to, usageLimit);
        return db.inTransaction(() -> {
            String code = PromoCodeGenerator.generateUnique(x -> promos.findByCode(x) != null);
            PromoCode p = new PromoCode(code, type, value, from, to, usageLimit, 0, true);
            promos.save(p);
            return p;
        });
    }

    public PromoCode updatePromoCode(PromoCode code, DiscountType type, double value, LocalDate from, LocalDate to,
                                     int usageLimit, boolean active) {
        Session.requireRole(UserRole.ADMIN);
        validatePromo(type, value, from, to, usageLimit);
        return db.inTransaction(() -> {
            PromoCode existing = promos.findByCodeForUpdate(code.getCode());
            if (existing == null) {
                throw new AppException("Promo code not found.");
            }
            if (usageLimit < existing.getTimesUsed()) {
                throw new IllegalArgumentException("The usage limit cannot be lower than "
                        + existing.getTimesUsed() + " uses so far.");
            }
            existing.update(type, value, from, to, usageLimit);
            existing.setActive(active);
            promos.update(existing);
            return existing;
        });
    }

    public void deletePromoCode(PromoCode code) {
        Session.requireRole(UserRole.ADMIN);
        db.inTransaction(() -> {
            PromoCode existing = promos.findByCode(code.getCode());
            if (existing == null) {
                throw new AppException("Promo code not found.");
            }
            if (existing.getTimesUsed() > 0) {
                throw new AppException("A promo code that was already used cannot be deleted. Deactivate it instead.");
            }
            promos.delete(existing.getCode());
            return null;
        });
    }

    public List<FlatDiscount> listFlatDiscounts() {
        Session.requireRole(UserRole.ADMIN);
        return flats.findAll();
    }

    public void createFlatDiscount(double percent, LocalDate from, LocalDate to) {
        User me = Session.requireRole(UserRole.ADMIN);
        validateFlat(percent, from, to);
        db.inTransaction(() -> {
            flats.save(new FlatDiscount(0, percent, from, to, true, me.getUserId()));
            return null;
        });
    }

    public void setFlatDiscountActive(FlatDiscount discount, boolean active) {
        Session.requireRole(UserRole.ADMIN);
        db.inTransaction(() -> {
            FlatDiscount d = flats.findById(discount.discountId());
            if (d == null) {
                throw new AppException("Discount not found.");
            }
            flats.update(new FlatDiscount(d.discountId(), d.percent(), d.dateFrom(), d.dateTo(), active, d.createdBy()));
            return null;
        });
    }

    public void deleteFlatDiscount(FlatDiscount discount) {
        Session.requireRole(UserRole.ADMIN);
        flats.delete(discount.discountId());
    }

    private void validatePromo(DiscountType type, double value, LocalDate from, LocalDate to, int usageLimit) {
        if (type == null) {
            throw new IllegalArgumentException("Select the discount type.");
        }
        if (value <= 0 || (type == DiscountType.PERCENTAGE && value > 100)) {
            throw new IllegalArgumentException("A percentage must be between 0 and 100; a fixed amount must be above 0.");
        }
        validateDates(from, to);
        if (usageLimit < 1 || usageLimit > 100_000) {
            throw new IllegalArgumentException("The usage limit must be between 1 and 100000.");
        }
    }

    private void validateFlat(double percent, LocalDate from, LocalDate to) {
        if (percent <= 0 || percent > MAX_FLAT_PERCENT) {
            throw new IllegalArgumentException("The discount must be above 0% and at most " + (int) MAX_FLAT_PERCENT + "%.");
        }
        validateDates(from, to);
    }

    private void validateDates(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Enter both dates.");
        }
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("The end date cannot be before the start date.");
        }
        if (to.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("The end date cannot be in the past.");
        }
    }
}
