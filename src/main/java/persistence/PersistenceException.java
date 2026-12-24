package persistence;

import util.AppException;

import java.sql.SQLException;

/**
 * Class diagram: PersistenceException. Thrown by every persistence handler when the database fails.
 * The message is safe to show on screen; the SQLException is kept as the cause.
 */
public class PersistenceException extends AppException {

    public PersistenceException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }

    /** Logs the technical details and picks a message the user can act on. */
    public static PersistenceException from(SQLException e) {
        System.err.println("Database error [" + e.getSQLState() + "/" + e.getErrorCode() + "]: " + e.getMessage());
        String state = e.getSQLState() == null ? "" : e.getSQLState();
        String message;
        if (e.getErrorCode() == 1062) {
            message = "This record already exists.";
        } else if (e.getErrorCode() == 1451) {
            message = "This record is still used by other records, so it cannot be deleted.";
        } else if (state.startsWith("08") || state.startsWith("28") || e.getErrorCode() == 1045) {
            message = "Cannot connect to the database. Check that MySQL is running and that the "
                    + "password in config/aeroline.properties is correct.";
        } else {
            message = "A database error occurred. Please try again.";
        }
        return new PersistenceException(message, e);
    }
}
