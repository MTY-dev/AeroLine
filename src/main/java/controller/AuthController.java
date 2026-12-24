package controller;

import model.AccountData;
import model.Passenger;
import model.User;
import model.enums.UserRole;
import persistence.DataBaseConnection;
import persistence.UserPersistenceHandler;
import util.AppException;
import util.PasswordHasher;
import util.Session;
import util.Validators;

/** Login, self-registration, own profile and password (not one of the twelve sequence diagrams). */
public class AuthController {

    private final DataBaseConnection db = DataBaseConnection.getInstance();
    private final UserPersistenceHandler users = new UserPersistenceHandler();
    private final UserManagementController accounts = new UserManagementController();

    /** Class diagram User.login(email, password) does the check; one message for "no such user" and "wrong password". */
    public User login(String login, String password) {
        String id = login == null ? "" : login.trim();
        if (id.isEmpty() || password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Enter your email or username and your password.");
        }
        User user = users.findByEmail(id);
        if (user == null || !user.login(id, password)) {
            throw new AppException("Wrong login or password.");
        }
        if (!user.isActive()) {
            throw new AppException("This account is inactive. Please contact the administrator.");
        }
        Session.login(user);
        return user;
    }

    public void logout() {
        Session.logout();
    }

    /** A new passenger signs up: the SD8 account steps, without the Admin. */
    public Passenger registerPassenger(AccountData data, String password, String pin) {
        if (Session.isLoggedIn()) {
            throw new AppException("Log out before registering a new account.");
        }
        return (Passenger) accounts.createAccount(data.name(), data.email(), data.phone(), UserRole.PASSENGER, data,
                password, pin);
    }

    public User getProfile() {
        User me = Session.requireLogin();
        User fresh = accounts.getAccount(me.getUserId());
        Session.login(fresh);
        return fresh;
    }

    /** Passenger: all fields. Manager: name, phone, email (airline, DOB and CNIC are changed by the Admin). Admin: username. */
    public User updateOwnProfile(AccountData form) {
        User me = Session.requireLogin();
        User u = accounts.getAccount(me.getUserId());
        accounts.applyChanges(u, form, false);
        User updated = accounts.updateAccount(u);
        Session.login(updated);
        return updated;
    }

    public void changePassword(String oldPassword, String newPassword) {
        User me = Session.requireLogin();
        db.inTransaction(() -> {
            User fresh = accounts.getAccount(me.getUserId());
            if (!PasswordHasher.verify(oldPassword, fresh.getPassword())) {
                throw new AppException("The current password is wrong.");
            }
            String valid = Validators.requirePassword(newPassword);
            if (valid.equals(oldPassword)) {
                throw new IllegalArgumentException("The new password must be different from the current one.");
            }
            fresh.changePassword(PasswordHasher.hash(valid));
            users.updatePassword(fresh);
            return null;
        });
    }
}
