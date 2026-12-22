package com.pandora.notification.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pandora.notification.entity.Notification;
import com.pandora.notification.enums.NotificationChannel;
import com.pandora.notification.enums.NotificationStatus;
import com.pandora.notification.enums.NotificationType;

import java.time.OffsetDateTime;

public record NotificationResponse(
        Long id,
        Long patronId,
        String recipientEmail,
        NotificationType type,
        NotificationChannel channel,
        String title,
        String content,
        Long referenceLoanId,
        String dedupKey,
        NotificationStatus status,
        @JsonProperty("isRead")
        boolean isRead,
        String errorMessage,
        OffsetDateTime sentAt,
        OffsetDateTime createdAt,
        boolean deduplicated
) {
    public static NotificationResponse from(Notification entity) {
        return from(entity, false);
    }

    public static NotificationResponse from(Notification entity, boolean deduplicated) {
        return new NotificationResponse(
                entity.getId(),
                entity.getPatronId(),
                entity.getRecipientEmail(),
                entity.getType(),
                entity.getChannel(),
                entity.getTitle(),
                entity.getContent(),
                entity.getReferenceLoanId(),
                entity.getDedupKey(),
                entity.getStatus(),
                entity.isRead(),
                entity.getErrorMessage(),
                entity.getSentAt(),
                entity.getCreatedAt(),
                deduplicated
        );
    }
}
