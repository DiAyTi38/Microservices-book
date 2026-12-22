package com.pandora.notification.dto;

import com.pandora.notification.enums.NotificationChannel;
import com.pandora.notification.enums.NotificationType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record SendNotificationRequest(
        @NotNull(message = "patronId is required")
        Long patronId,

        @Email(message = "recipientEmail must be a valid email address")
        @Size(max = 255, message = "recipientEmail must not exceed 255 characters")
        String recipientEmail,

        @Size(max = 255, message = "recipientName must not exceed 255 characters")
        String recipientName,

        @NotNull(message = "type is required")
        NotificationType type,

        NotificationChannel channel,

        @Size(max = 255, message = "title must not exceed 255 characters")
        String title,

        String content,

        Long referenceLoanId,

        @Size(max = 255, message = "dedupKey must not exceed 255 characters")
        String dedupKey,

        Map<String, Object> templateVariables
) {
    public NotificationChannel resolvedChannel() {
        return channel != null ? channel : NotificationChannel.BOTH;
    }
}
