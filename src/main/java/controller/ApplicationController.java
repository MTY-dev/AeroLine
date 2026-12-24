package controller;

import persistence.DataBaseConnection;
import services.SeatHoldService;

/**
 * System events of the application itself (GRASP Controller for start and stop), so the JavaFX layer
 * never touches the persistence layer.
 */
public class ApplicationController {

    /** Opens the database connection; throws PersistenceException with a readable message when it fails. */
    public void start() {
        DataBaseConnection.getInstance().connect();
        // Frees expired seat holds and unpaid reservations on start and then every minute.
        SeatHoldService.startSweeper(() -> new ReservationController().releaseExpired());
    }

    public void stop() {
        SeatHoldService.stopSweeper();
        DataBaseConnection.getInstance().close();
    }
}
