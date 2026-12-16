package com.pandora.fine.dto.external;

import java.util.Map;

public record NotificationSendRequest(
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
