package services;

import java.security.SecureRandom;

/**
 * Makes promo codes. Separate from IDGenerator on purpose:
 * promo codes are not sequential IDs.
 */
public final class PromoCodeGenerator {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I to avoid typing mistakes
    private static final int LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    @FunctionalInterface
    public interface ExistsCheck {
        boolean exists(String code);
    }

    private PromoCodeGenerator() {
    }

    public static String generate() {
        StringBuilder sb = new StringBuilder(LENGTH);

        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }

        return sb.toString();
    }

    public static String generateUnique(ExistsCheck check) {
        for (int attempt = 0; attempt < 20; attempt++) {
            String code = generate();

            if (!check.exists(code)) {
                return code;
            }
        }

        throw new IllegalStateException("Could not generate a unique promo code.");
    }
}