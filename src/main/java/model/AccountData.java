package model;

import java.time.LocalDate;

/**
 * Forms Value for Account creation
 * Unfilled Fields are kept NULL.
 */
public record AccountData(
        String userId,
        String username,
        String name,
        LocalDate dateOfBirth,
        String passportNumber,
        String cnic,
        String phone,
        String email,
        Integer airlineId
) {
}