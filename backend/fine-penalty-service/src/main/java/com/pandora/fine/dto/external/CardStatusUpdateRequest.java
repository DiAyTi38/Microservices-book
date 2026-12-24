package com.pandora.fine.dto.external;

public record CardStatusUpdateRequest(
        String status,
        String lockReason
) {
    public static CardStatusUpdateRequest lockForOverdue() {
        return new CardStatusUpdateRequest("LOCKED", "OVERDUE_FINE");
    }

    public static CardStatusUpdateRequest lockForLostBook() {
        return new CardStatusUpdateRequest("LOCKED", "LOST_BOOK_FINE");
    }

    public static CardStatusUpdateRequest activate() {
        return new CardStatusUpdateRequest("ACTIVE", null);
    }
}
