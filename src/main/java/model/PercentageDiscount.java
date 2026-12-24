package model;

/** Class diagram: PercentageDiscount. A percentage of the fare, e.g. 10%. */
public class PercentageDiscount implements DiscountStrategy {

    @Override
    public double apply(double fare, double value) {
        return fare * value / 100.0;
    }
}
