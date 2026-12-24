package services;

import model.Admin;
import model.AccountData;
import model.Airline;
import model.FlightOperationManager;
import model.Passenger;
import model.User;
import model.enums.AccountStatus;
import model.enums.UserRole;
import util.PasswordHasher;

/**
 * GoF Factory: SD8 3.1.4 &lt;&lt;create&gt;&gt; User(name, email, phoneNumber, role, Active).
 * Picks the right subclass for the role; callers never use new Passenger/Admin/FlightOperationManager.
 * Values must already be validated; the password is hashed here.
 */
public final class UserFactory {

    private UserFactory() {
    }

    public static User create(String name, String email, String phoneNumber, UserRole role, AccountData details,
                              Airline airline, String password) {
        String hash = PasswordHasher.hash(password);
        return switch (role) {
            case PASSENGER -> new Passenger(null, name, email, phoneNumber, hash, AccountStatus.ACTIVE,
                    details.passportNumber(), details.cnic(), details.dateOfBirth());
            case MANAGER -> new FlightOperationManager(null, name, email, phoneNumber, hash, AccountStatus.ACTIVE,
                    airline, details.cnic(), details.dateOfBirth());
            case ADMIN -> new Admin(null, details.username(), hash, AccountStatus.ACTIVE);
        };
    }
}
