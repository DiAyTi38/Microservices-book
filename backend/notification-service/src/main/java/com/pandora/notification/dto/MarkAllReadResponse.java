package com.pandora.notification.dto;

public record MarkAllReadResponse(
        Long patronId,
        int updatedCount
) {
}
