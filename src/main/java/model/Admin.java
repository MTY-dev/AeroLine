package model;

import model.enums.AccountStatus;
import model.enums.UserRole;

/** Class diagram: Admin. Signs in with a username; has no name or email. */
public class Admin extends User {

    public Admin(String userId, String username, String password, AccountStatus status) {
        super(userId, null, null, null, password, status);
        setUsername(username);
    }

    @Override
    public String getRole() {
        return UserRole.ADMIN.name();
    }

    @Override
    public UserRole getUserRole() {
        return UserRole.ADMIN;
    }
}
