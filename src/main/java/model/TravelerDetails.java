package model;

/** The person who flies. The account holder pays and owns the reservation (not in the class diagram). */
public record TravelerDetails(boolean self, String name, String passport, String phone, String email) {

    public static TravelerDetails forSelf(Passenger p) {
        return new TravelerDetails(true, p.getName(), p.getPassportNumber(), p.getPhoneNumber(), p.getEmail());
    }
}
