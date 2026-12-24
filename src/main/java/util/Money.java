package util;

/** Rounding and display of money amounts (PKR). Used by the model and the UI. */
public final class Money {

    private Money() {
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public static String format(double value) {
        return String.format("PKR %,.0f", value);
    }
}
