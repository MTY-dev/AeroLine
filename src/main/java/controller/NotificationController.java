package controller;

import model.Notification;
import model.User;
import persistence.NotificationPersistenceHandler;
import util.Session;

import java.util.List;

/** Notifications panel for every role (not in the sequence diagrams). */
public class NotificationController {

    private final NotificationPersistenceHandler notifications = new NotificationPersistenceHandler();

    public List<Notification> getMyNotifications() {
        User me = Session.requireLogin();
        return notifications.findByUser(me.getUserId());
    }

    public int getUnreadCount() {
        User me = Session.requireLogin();
        return notifications.unreadCount(me.getUserId());
    }

    public void markRead(Notification n) {
        User me = Session.requireLogin();
        notifications.markRead(n.notificationId(), me.getUserId());
    }

    public void markAllRead() {
        User me = Session.requireLogin();
        notifications.markAllRead(me.getUserId());
    }

    public void delete(Notification n) {
        User me = Session.requireLogin();
        notifications.deleteOwn(n.notificationId(), me.getUserId());
    }
}
