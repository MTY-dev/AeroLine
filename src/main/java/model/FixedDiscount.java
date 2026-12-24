package model;

/** Class diagram: FixedDiscount. A fixed amount off, e.g. PKR 2,000. */
public class FixedDiscount implements DiscountStrategy {

    @Override
    public double apply(double fare, double value) {
        return value;
    }
}
