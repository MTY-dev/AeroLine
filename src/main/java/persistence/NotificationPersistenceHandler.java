
package persistence;

import model.Notification;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class NotificationPersistenceHandler
        implements PersistenceHandler<Notification, String> {

    @Override
    public void save(Notification n) {
        Rows.update("INSERT INTO notifications "
                        + "(notification_id, user_id, title, message, type, action_ref) "
                        + "VALUES (?,?,?,?,?,?)",
                n.notificationId(),
                n.userId(),
                n.title(),
                n.message(),
                n.type(),
                n.actionRef()
        );
    }

    @Override
    public void update(Notification n) {
        Rows.update("UPDATE notifications SET is_read = ? WHERE notification_id = ?",
                n.read(),
                n.notificationId()
        );
    }

    @Override
    public void delete(String id) {
        Rows.update("DELETE FROM notifications WHERE notification_id = ?",
                id
        );
    }

    @Override
    public Notification findById(String id) {
        return Rows.one("SELECT * FROM notifications WHERE notification_id = ?",
                NotificationPersistenceHandler::map,
                id
        );
    }

    @Override
    public List<Notification> findAll() {
        return Rows.query("SELECT * FROM notifications ORDER BY created_at DESC",
                NotificationPersistenceHandler::map
        );
    }

    public List<Notification> findByUser(String userId) {
        return Rows.query("SELECT * FROM notifications "
                        + "WHERE user_id = ? "
                        + "ORDER BY created_at DESC, notification_id DESC",
                NotificationPersistenceHandler::map,
                userId
        );
    }

    public int unreadCount(String userId) {
        return Rows.count("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = FALSE",
                userId
        );
    }

    public void markRead(String notificationId, String userId) {
        Rows.update("UPDATE notifications SET is_read = TRUE "
                        + "WHERE notification_id = ? AND user_id = ?",
                notificationId,
                userId
        );
    }

    public void markAllRead(String userId) {
        Rows.update("UPDATE notifications SET is_read = TRUE WHERE user_id = ?",
                userId
        );
    }

    public void deleteOwn(String notificationId, String userId) {
        Rows.update("DELETE FROM notifications WHERE notification_id = ? AND user_id = ?",
                notificationId,
                userId
        );
    }

    private static Notification map(ResultSet rs) throws SQLException {
        return new Notification(
                rs.getString("notification_id"),
                rs.getString("user_id"),
                rs.getString("title"),
                rs.getString("message"),
                rs.getString("type"),
                rs.getBoolean("is_read"),
                Rows.dateTime(rs, "created_at"),
                rs.getString("action_ref")
        );
    }
}
