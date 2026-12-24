package model.enums;

public enum DiscountType {
    PERCENTAGE, FIXED;

    @Override
    public String toString() {
        return name().charAt(0)
                + name().substring(1).toLowerCase()
                .replace('_', ' ');
    }
}