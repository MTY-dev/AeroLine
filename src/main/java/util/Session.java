package util;

import model.User;
import model.enums.UserRole;
import java.util.Arrays;

/**
 * Holds the logged-in user. Controllers call requireRole before they change data.
 */
public final class Session {

    private static User currentUser;

    private Session() {
    }

    public static void login(User user) {
        currentUser = user;
    }

    public static void logout() {
        currentUser = null;
    }

    public static User getUser() {
        return currentUser;
    }

    public static boolean isLoggedIn() {
        return currentUser != null;
    }

    public static User requireLogin() {
        if (currentUser == null) {
            throw new SecurityException("Please log in first.");
        }

        return currentUser;
    }

    public static User requireRole(UserRole... allowed) {
        User user = requireLogin();

        if (!Arrays.asList(allowed).contains(user.getUserRole())) {
            throw new SecurityException(
                    "Your account type (" + user.getUserRole() + ") is not allowed to do this."
            );
        }

        return user;
    }
}