package model;

import model.enums.DiscountType;

/** Class diagram: DiscountStrategy (GoF Strategy). How a promo code's value becomes a discount. */
public interface DiscountStrategy {

    double apply(double fare, double value);

    /** Factory method: the strategy that matches the type stored in promo_codes.discount_type. */
    static DiscountStrategy forType(DiscountType type) {
        return type == DiscountType.PERCENTAGE ? new PercentageDiscount() : new FixedDiscount();
    }
}
