package model;

import model.enums.DiscountType;
import util.Money;

import java.time.LocalDate;

/** Class diagram: PromoCode. Delegates the discount calculation to its DiscountStrategy. */
public class PromoCode {

    private final String code;
    private DiscountType discountType;
    private double discountValue;
    private LocalDate validFrom;
    private LocalDate validTo;
    private int usageLimit;
    private int timesUsed;
    private DiscountStrategy strategy;

    // Not in the class diagram: the admin can switch a code off without deleting it.
    private boolean active;

    public PromoCode(String code, DiscountType discountType, double discountValue, LocalDate validFrom,
                     LocalDate validTo, int usageLimit, int timesUsed, boolean active) {
        this.code = code;
        this.timesUsed = timesUsed;
        this.active = active;
        update(discountType, discountValue, validFrom, validTo, usageLimit);
    }

    /** SD6 2.1.3: switched on, today within the validity dates, and the flight is still sold. */
    public boolean isValid(Flight f, LocalDate today) {
        return active && !today.isBefore(validFrom) && !today.isAfter(validTo)
                && (f == null || f.isOpenForSale());
    }

    /** SD6 2.1.5 */
    public boolean hasReachedLimit() {
        return timesUsed >= usageLimit;
    }

    /** SD6 2.1.9 / 3.1.1.1: the discount never exceeds the fare. */
    public double calculateDiscount(double fare) {
        return Money.round2(Math.min(strategy.apply(fare, discountValue), fare));
    }

    /** SD6 3.1.3 */
    public void incrementUsage() {
        if (hasReachedLimit()) {
            throw new IllegalStateException("This promo code has reached its usage limit.");
        }
        timesUsed++;
    }

    /** A cancelled reservation gives its use back. */
    public void releaseUsage() {
        if (timesUsed > 0) {
            timesUsed--;
        }
    }

    /** Admin edit. The strategy follows the type. */
    public void update(DiscountType type, double value, LocalDate from, LocalDate to, int limit) {
        if (value <= 0 || limit <= 0 || from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Invalid promo code values.");
        }
        this.discountType = type;
        this.discountValue = value;
        this.validFrom = from;
        this.validTo = to;
        this.usageLimit = limit;
        this.strategy = DiscountStrategy.forType(type);
    }

    public void setActive(boolean active) { this.active = active; }

    public String getCode() { return code; }
    public DiscountType getDiscountType() { return discountType; }
    public double getDiscountValue() { return discountValue; }
    public LocalDate getValidFrom() { return validFrom; }
    public LocalDate getValidTo() { return validTo; }
    public int getUsageLimit() { return usageLimit; }
    public int getTimesUsed() { return timesUsed; }
    public DiscountStrategy getStrategy() { return strategy; }
    public boolean isActive() { return active; }
}
