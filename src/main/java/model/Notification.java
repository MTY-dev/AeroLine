package model;

import java.time.LocalDateTime;

public record Notification(
        String notificationId,
        String userId,
        String title,
        String message,
        String type,
        boolean read,
        LocalDateTime createdAt,
        String actionRef
) {
}