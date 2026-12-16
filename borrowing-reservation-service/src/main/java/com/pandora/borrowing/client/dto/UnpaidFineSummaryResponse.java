package com.pandora.borrowing.client.dto;

public record UnpaidFineSummaryResponse(
        Long patronId,
        int unpaidCount,
        long totalUnpaidAmount
) {
}
