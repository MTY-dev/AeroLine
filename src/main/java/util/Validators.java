package util;

import java.time.LocalDate;
import java.time.Period;
import java.util.regex.Pattern;

/**
 * Every method returns the cleaned value or throws IllegalArgumentException
 * with a friendly message.
 */
public final class Validators {

    private static final Pattern EMAIL =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private static final Pattern NAME =
            Pattern.compile("^[\\p{L} .'-]{2,100}$");

    private static final Pattern USERNAME =
            Pattern.compile("^[A-Za-z0-9._]{3,30}$");

    private static final Pattern CNIC =
            Pattern.compile("^\\d{5}-\\d{7}-\\d$");

    private static final Pattern PASSPORT =
            Pattern.compile("^[A-Z0-9]{6,9}$");

    private static final Pattern PHONE =
            Pattern.compile("^\\+?\\d{10,15}$");

    private static final Pattern PIN =
            Pattern.compile("^\\d{4}$");

    private Validators() {
    }

    public static String requireText(String value, String label, int min, int max) {
        String v = value == null ? "" : value.trim();

        if (v.length() < min || v.length() > max) {
            throw new IllegalArgumentException(
                    label + " must be between " + min + " and " + max + " characters."
            );
        }

        return v;
    }

    public static String requireName(String value) {
        String v = value == null ? "" : value.trim();

        if (!NAME.matcher(v).matches()) {
            throw new IllegalArgumentException(
                    "Enter a valid name (letters only, at least 2 characters)."
            );
        }

        return v;
    }

    public static String requireUsername(String value) {
        String v = value == null ? "" : value.trim();

        if (!USERNAME.matcher(v).matches()) {
            throw new IllegalArgumentException(
                    "Username must be 3 to 30 characters: letters, digits, dot or underscore."
            );
        }

        return v;
    }

    public static String requireEmail(String value) {
        String v = value == null ? "" : value.trim().toLowerCase();

        if (!EMAIL.matcher(v).matches()) {
            throw new IllegalArgumentException(
                    "Enter a valid email address, for example name@example.com."
            );
        }

        return v;
    }

    public static String requirePhone(String value) {
        String v = value == null ? "" : value.replaceAll("[\\s-]", "");

        if (!PHONE.matcher(v).matches()) {
            throw new IllegalArgumentException(
                    "Enter a valid phone number with 10 to 15 digits."
            );
        }

        return v;
    }

    public static String requireCnic(String value) {
        String v = value == null ? "" : value.trim();

        if (!CNIC.matcher(v).matches()) {
            throw new IllegalArgumentException(
                    "CNIC must look like 12345-1234567-1."
            );
        }

        return v;
    }

    public static String requirePassport(String value) {
        String v = value == null ? "" : value.trim().toUpperCase();

        if (!PASSPORT.matcher(v).matches()) {
            throw new IllegalArgumentException(
                    "Passport number must be 6 to 9 letters or digits."
            );
        }

        return v;
    }

    public static LocalDate requireDob(LocalDate dob, int minAge) {
        if (dob == null) {
            throw new IllegalArgumentException("Enter the date of birth.");
        }

        if (dob.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Date of birth cannot be in the future.");
        }

        int age = Period.between(dob, LocalDate.now()).getYears();

        if (age < minAge) {
            throw new IllegalArgumentException(
                    "You must be at least " + minAge + " years old."
            );
        }

        if (age > 120) {
            throw new IllegalArgumentException("Enter a valid date of birth.");
        }

        return dob;
    }

    public static String requirePassword(String value) {
        String v = value == null ? "" : value;

        if (v.length() < 8 || !v.matches(".*[A-Za-z].*") || !v.matches(".*\\d.*")) {
            throw new IllegalArgumentException(
                    "Password must have at least 8 characters, a letter and a digit."
            );
        }

        return v;
    }

    public static String requirePin(String value) {
        String v = value == null ? "" : value.trim();

        if (!PIN.matcher(v).matches()) {
            throw new IllegalArgumentException("PIN must be exactly 4 digits.");
        }

        return v;
    }

    public static double requirePositiveAmount(double value, String label) {
        if (Double.isNaN(value) || value <= 0) {
            throw new IllegalArgumentException(label + " must be greater than zero.");
        }

        return Math.round(value * 100.0) / 100.0;
    }
}