package com.mednexus.notification;

import java.time.LocalDateTime;
import java.util.List;

public final class NotificationDto {

    private NotificationDto() {}

    public record Response(Long id, String type, String title, String message, String link,
                           boolean read, LocalDateTime createdAt) {

        public static Response from(Notification n) {
            return new Response(n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.getLink(),
                    n.isRead(), n.getCreatedAt());
        }
    }

    public record ListResponse(long unreadCount, List<Response> items) {}
}
