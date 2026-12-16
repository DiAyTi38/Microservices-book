package com.pandora.borrowing.client.dto;

public record UpdateCopyStatusRequest(
        String expectedCurrentStatus,
        String newStatus
) {
}
