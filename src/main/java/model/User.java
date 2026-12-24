package model;

import model.enums.AccountStatus;
import model.enums.UserRole;
import util.PasswordHasher;

import java.time.LocalDateTime;

/**
 * Base of every account (class diagram: User). Passenger, Admin and FlightOperationManager
 * extend it and each answers getRole() in its own way (polymorphism).
 *
 * userId is a String because the database keys are VARCHAR ("PAS-000001");
 * the diagram shows int. password holds the PBKDF2 hash, never the plain text.
 */
public abstract class User {

    private String userId;
    private String name;
    private String email;
    private String phoneNumber;
    private String password;
    private AccountStatus status;

    // Not in the class diagram: Admin signs in with a username; creation time is shown on the accounts screen.
    private String username;
    private LocalDateTime createdAt;

    protected User(String userId, String name, String email, String phoneNumber, String password,
                   AccountStatus status) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.password = password;
        this.status = status == null ? AccountStatus.ACTIVE : status;
    }

    /** True when the login (email, or username for the Admin) and the password match this account. */
    public boolean login(String email, String password) {
        if (email == null || password == null) {
            return false;
        }
        String login = email.trim();
        boolean sameLogin = login.equalsIgnoreCase(this.email == null ? "" : this.email)
                || login.equalsIgnoreCase(username == null ? "" : username);
        return sameLogin && PasswordHasher.verify(password, this.password);
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    /** Role name as in the class diagram (String). */
    public abstract String getRole();

    /** The same role as a type, used for access checks. */
    public abstract UserRole getUserRole();

    public String getDisplayName() {
        return name != null ? name : username;
    }

    public String getUserId() { return userId; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPhoneNumber() { return phoneNumber; }
    public String getPassword() { return password; }
    public AccountStatus getStatus() { return status; }
    public String getUsername() { return username; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    /** Set once, by the persistence layer, when the account is first saved. */
    public void assignId(String userId) {
        if (this.userId != null) {
            throw new IllegalStateException("The account already has an id.");
        }
        this.userId = userId;
    }

    public void updateContact(String name, String email, String phoneNumber) {
        this.name = name;
        this.email = email;
        this.phoneNumber = phoneNumber;
    }

    /** newHash must already be hashed with PasswordHasher. */
    public void changePassword(String newHash) {
        this.password = newHash;
    }

    public void setStatus(AccountStatus status) { this.status = status; }
    public void setUsername(String username) { this.username = username; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
