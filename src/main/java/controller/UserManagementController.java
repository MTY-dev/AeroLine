package controller;

import model.AccountData;
import model.Admin;
import model.Airline;
import model.FlightOperationManager;
import model.Passenger;
import model.User;
import model.Wallet;
import model.enums.AccountStatus;
import model.enums.UserRole;
import persistence.AirlinePersistenceHandler;
import persistence.DataBaseConnection;
import persistence.ReservationPersistenceHandler;
import persistence.UserPersistenceHandler;
import persistence.WalletPersistenceHandler;
import services.UserFactory;
import util.AppException;
import util.IDGenerator;
import util.PasswordHasher;
import util.Session;
import util.Validators;


import java.util.List;

/** Class diagram: UserManagementController (GRASP Controller). SD8 Manage Users (Admin). */
public class UserManagementController {

    private static final int MANAGER_MIN_AGE = 18;

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final UserPersistenceHandler userPersistence = new UserPersistenceHandler();
    private final WalletPersistenceHandler walletPersistence = new WalletPersistenceHandler();
    private final AirlinePersistenceHandler airlinePersistence = new AirlinePersistenceHandler();
    private final ReservationPersistenceHandler reservationPersistence = new ReservationPersistenceHandler();

    /**
     * SD8 3.1 addAccount(name, email, phoneNumber, role): 3.1.1 validateDetails, 3.1.2 existsByEmailOrPhone,
     * 3.1.4 &lt;&lt;create&gt;&gt; User (UserFactory), 3.1.5 save(user). details holds the role's other fields
     * (passport, CNIC, date of birth, airline, username); pin is the passenger's first wallet PIN.
     */
    public User addAccount(String name, String email, String phoneNumber, UserRole role, AccountData details,
                           String password, String pin) {
        Session.requireRole(UserRole.ADMIN);
        return createAccount(name, email, phoneNumber, role, details, password, pin);
    }

    /** The SD8 steps without the Admin check; also used by self-registration (AuthController). */
    User createAccount(String name, String email, String phoneNumber, UserRole role, AccountData details,
                       String password, String pin) {
        if (role == null) {
            throw new IllegalArgumentException("Select the account type.");
        }
        AccountData valid = validateDetails(name, email, phoneNumber, role, details, password, pin);
        return db.inTransaction(() -> {
            if (role != UserRole.ADMIN && userPersistence.existsByEmailOrPhone(valid.email(), valid.phone())) {
                throw new AppException("An account with this email or phone number already exists.");
            }
            Airline airline = role == UserRole.MANAGER ? requireAirline(valid.airlineId()) : null;
            User user = UserFactory.create(valid.name(), valid.email(), valid.phone(), role, valid, airline, password);
            return addAccount(user, pin);
        });
    }

    /**
     * Class diagram addAccount(u): the remaining uniqueness checks, the new id and 3.1.5 save(user).
     * A passenger also gets an empty wallet protected by the given PIN.
     */
    public User addAccount(User u, String pin) {
        if (Session.isLoggedIn()) {
            Session.requireRole(UserRole.ADMIN);
        } else if (!(u instanceof Passenger)) {
            throw new SecurityException("Only passengers can register themselves.");
        }
        return db.inTransaction(() -> {
            checkIdentityFree(u, null);
            u.assignId(switch (u.getUserRole()) {
                case PASSENGER -> IDGenerator.nextPassengerId();
                case MANAGER -> IDGenerator.nextManagerId();
                case ADMIN -> IDGenerator.nextAdminId();
            });
            userPersistence.save(u);
            if (u instanceof Passenger p) {
                Wallet wallet = new Wallet(IDGenerator.walletIdFor(p.getUserId()), 0, PasswordHasher.hash(pin));
                walletPersistence.save(wallet);
                p.setWallet(wallet);
            }
            return u;
        });
    }

    /** Admin edits an account from the form. */
    public User updateAccount(AccountData data) {
        Session.requireRole(UserRole.ADMIN);
        User u = getAccount(data.userId());
        applyChanges(u, data, true);
        return updateAccount(u);
    }

    /** Class diagram updateAccount(u): checks that email, phone, passport and CNIC stay unique, then saves. */
    public User updateAccount(User u) {
        Session.requireLogin();
        return db.inTransaction(() -> {
            if (!(u instanceof Admin) && userPersistence.existsByEmailOrPhone(u.getEmail(), u.getPhoneNumber(),
                    u.getUserId())) {
                throw new AppException("An account with this email or phone number already exists.");
            }
            checkIdentityFree(u, u.getUserId());
            userPersistence.update(u);
            return u;
        });
    }

    /** Validates the form values and copies them into the account. fullEdit = false: a manager editing his or her own profile. */
    void applyChanges(User u, AccountData d, boolean fullEdit) {
        if (u instanceof Admin) {
            u.setUsername(Validators.requireUsername(d.username()));
            return;
        }
        u.updateContact(Validators.requireName(d.name()), Validators.requireEmail(d.email()),
                Validators.requirePhone(d.phone()));
        if (u instanceof Passenger p) {
            p.updateIdentity(Validators.requirePassport(d.passportNumber()), Validators.requireCnic(d.cnic()),
                    Validators.requireDob(d.dateOfBirth(), 0));
        } else if (u instanceof FlightOperationManager m && fullEdit) {
            m.assignAirline(requireAirline(d.airlineId()), Validators.requireCnic(d.cnic()),
                    Validators.requireDob(d.dateOfBirth(), MANAGER_MIN_AGE));
        }
    }

    /** Passengers with reservations are kept for the records: set them Inactive instead. */
    public void deleteAccount(String userId) {
        User me = Session.requireRole(UserRole.ADMIN);
        if (me.getUserId().equals(userId)) {
            throw new AppException("You cannot delete your own account.");
        }
        db.inTransaction(() -> {
            User target = getAccount(userId);
            if (target instanceof Passenger) {
                if (userPersistence.countActiveReservations(userId) > 0) {
                    throw new AppException("This passenger has active reservations. Set the account to Inactive instead.");
                }
                if (!reservationPersistence.findByPassenger(userId).isEmpty()) {
                    throw new AppException("This passenger has reservation history. Set the account to Inactive instead.");
                }
            }
            userPersistence.delete(userId);
            return null;
        });
    }

    public void setStatus(User u, AccountStatus status) {
        User me = Session.requireRole(UserRole.ADMIN);
        if (me.getUserId().equals(u.getUserId())) {
            throw new AppException("You cannot deactivate your own account.");
        }
        User target = getAccount(u.getUserId());
        target.setStatus(status);
        userPersistence.updateStatus(target);
    }

    public void resetPassword(User u, String newPassword) {
        Session.requireRole(UserRole.ADMIN);
        String valid = Validators.requirePassword(newPassword);
        User target = getAccount(u.getUserId());
        target.changePassword(PasswordHasher.hash(valid));
        userPersistence.updatePassword(target);
    }

    public List<User> search(UserRole role, AccountStatus status, String text) {
        Session.requireRole(UserRole.ADMIN);
        return userPersistence.search(role, status, text);
    }

    public User getAccount(String userId) {
        Session.requireLogin();
        User u = userPersistence.findById(userId);
        if (u == null) {
            throw new AppException("Account not found.");
        }
        return u;
    }

    public List<Airline> getAirlines() {
        Session.requireRole(UserRole.ADMIN);
        return airlinePersistence.findAll();
    }

    /** SD8 3.1.1: every value of the form for this role; returns them cleaned. */
    private AccountData validateDetails(String name, String email, String phoneNumber, UserRole role,
                                        AccountData d, String password, String pin) {
        Validators.requirePassword(password);
        AccountData details = d == null ? new AccountData(null, null, null, null, null, null, null, null, null) : d;
        return switch (role) {
            case PASSENGER -> {
                Validators.requirePin(pin);
                yield new AccountData(null, null, Validators.requireName(name),
                        Validators.requireDob(details.dateOfBirth(), 0),
                        Validators.requirePassport(details.passportNumber()), Validators.requireCnic(details.cnic()),
                        Validators.requirePhone(phoneNumber), Validators.requireEmail(email), null);
            }
            case MANAGER -> new AccountData(null, null, Validators.requireName(name),
                    Validators.requireDob(details.dateOfBirth(), MANAGER_MIN_AGE), null,
                    Validators.requireCnic(details.cnic()), Validators.requirePhone(phoneNumber),
                    Validators.requireEmail(email), details.airlineId());
            case ADMIN -> new AccountData(null, Validators.requireUsername(details.username()), null, null, null,
                    null, null, null, null);
        };
    }

    private void checkIdentityFree(User u, String exceptId) {
        if (u instanceof Passenger p) {
            if (userPersistence.passportTaken(p.getPassportNumber(), exceptId)) {
                throw new AppException("An account with this passport number already exists.");
            }
            if (userPersistence.passengerCnicTaken(p.getCnic(), exceptId)) {
                throw new AppException("An account with this CNIC already exists.");
            }
        } else if (u instanceof FlightOperationManager m) {
            if (userPersistence.managerCnicTaken(m.getCnic(), exceptId)) {
                throw new AppException("A manager with this CNIC already exists.");
            }
        } else if (userPersistence.usernameTaken(u.getUsername(), exceptId)) {
            throw new AppException("This username is already taken.");
        }
    }

    private Airline requireAirline(Integer airlineId) {
        if (airlineId == null) {
            throw new IllegalArgumentException("Select the airline.");
        }
        Airline airline = airlinePersistence.findById(airlineId);
        if (airline == null) {
            throw new IllegalArgumentException("The selected airline does not exist.");
        }
        return airline;
    }

}
