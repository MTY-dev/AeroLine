package services;

import model.Notification;
import model.Passenger;
import persistence.NotificationPersistenceHandler;
import util.IDGenerator;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Class diagram: NotificationService. Sends in-app notifications. Must be called inside the caller's
 * transaction, so a notification is only saved when the change it reports is saved too.
 */
public class NotificationService {

    private final NotificationPersistenceHandler notifications = new NotificationPersistenceHandler();

    public void notifyPassenger(Passenger p, String message) {
        notifyPassenger(p, "AeroLine", message, "INFO", null);
    }

    public void notifyPassenger(Passenger p, String title, String message, String type, String actionRef) {
        notifyUser(p.getUserId(), title, message, type, actionRef);
    }

    /** Each passenger is told once, even when he or she has several reservations on the flight. */
    public void notifyPassengers(List<Passenger> ps, String message) {
        notifyPassengers(ps, "AeroLine", message, "FLIGHT");
    }

    public void notifyPassengers(List<Passenger> ps, String title, String message, String type) {
        Set<String> done = new LinkedHashSet<>();
        for (Passenger p : ps) {
            if (done.add(p.getUserId())) {
                notifyPassenger(p, title, message, type, null);
            }
        }
    }

    /** Admins and managers (complaints) are told the same way. */
    public void notifyUser(String userId, String title, String message, String type, String actionRef) {
        notifications.save(new Notification(IDGenerator.nextNotificationId(), userId, title, message, type,
                false, null, actionRef));
    }
}
