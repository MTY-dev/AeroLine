package model;

import java.time.LocalDate;

public record FlatDiscount(
        int discountId,
        double percent,
        LocalDate dateFrom,
        LocalDate dateTo,
        boolean active,
        String createdBy
) {
}