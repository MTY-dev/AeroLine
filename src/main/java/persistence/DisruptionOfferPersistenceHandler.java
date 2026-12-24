
package persistence;

import model.DisruptionOffer;
import model.enums.OfferStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class DisruptionOfferPersistenceHandler
        implements PersistenceHandler<DisruptionOffer, Integer> {

    @Override
    public void save(DisruptionOffer o) {
        insert(o);
    }

    /**
     * Returns the new offer_id; it is stored in the passenger's
     * notification as action_ref.
     */
    public int insert(DisruptionOffer o) {
        return Rows.insertReturningKey("INSERT INTO disruption_offers (reservation_id, alt_flight_id) VALUES (?,?)",
                o.reservationId(), o.altFlightId()
        );
    }

    @Override
    public void update(DisruptionOffer o) {
        setStatus(o.offerId(), o.status());
    }

    @Override
    public void delete(Integer id) {
        Rows.update("DELETE FROM disruption_offers WHERE offer_id = ?",
                id);
    }

    @Override
    public DisruptionOffer findById(Integer id) {
        return Rows.one("SELECT * FROM disruption_offers WHERE offer_id = ?",
                DisruptionOfferPersistenceHandler::map, id);
    }

    @Override
    public List<DisruptionOffer> findAll() {
        return Rows.query("SELECT * FROM disruption_offers ORDER BY created_at DESC",
                DisruptionOfferPersistenceHandler::map);
    }

    public List<DisruptionOffer> findOpenByReservation(
            String reservationId) {
        return Rows.query("SELECT * FROM disruption_offers WHERE reservation_id = ? AND status = 'OFFERED'",
                DisruptionOfferPersistenceHandler::map, reservationId);
    }

    public void setStatus(int offerId, OfferStatus status) {
        Rows.update("UPDATE disruption_offers SET status = ? WHERE offer_id = ?",
                status.name(), offerId);
    }

    /**
     * Closes the other open offers once the passenger accepted one.
     */
    public void expireOpen(String reservationId) {
        Rows.update("UPDATE disruption_offers SET status = 'EXPIRED' WHERE reservation_id = ? AND status = 'OFFERED'",
                reservationId);
    }

    private static DisruptionOffer map(ResultSet rs) throws SQLException {
        return new DisruptionOffer(
                rs.getInt("offer_id"),
                rs.getString("reservation_id"),
                rs.getInt("alt_flight_id"),
                OfferStatus.valueOf(rs.getString("status")),
                Rows.dateTime(rs, "created_at")
        );
    }
}
