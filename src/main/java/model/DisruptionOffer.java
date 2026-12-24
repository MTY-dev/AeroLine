package model;

import model.enums.OfferStatus;
import java.time.LocalDateTime;

public record DisruptionOffer(
        int offerId,
        String reservationId,
        int altFlightId,
        OfferStatus status,
        LocalDateTime createdAt
) {
}