package model;

/**
 * A flight with the price shown to the passenger
 * (after any flat discount, before seat surcharge).
 */
public record FlightOffer(
        Flight flight,
        double price,
        double originalPrice
) {

    public boolean hasDiscount() {
        return price < originalPrice;
    }
}