package com.pandora.borrowing.client.dto;

import java.util.Map;

public record SendNotificationRequest(
        Long patronId,
        String recipientEmail,
        String recipientName,
        String type,
        String channel,
        String title,
        Long referenceLoanId,
        String dedupKey,
        Map<String, Object> templateVariables
) {
}
