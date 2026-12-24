package util;


/**
 * Unchecked exception whose message is safe to show to the user.
 */
public class AppException extends RuntimeException {

    public AppException(String message) {
        super(message);
    }

    /**
     * Logs the technical details to the console and returns a friendly exception.
     */
}