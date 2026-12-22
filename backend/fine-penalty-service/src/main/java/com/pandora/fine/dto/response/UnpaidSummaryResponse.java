package com.pandora.fine.dto.response;

public record UnpaidSummaryResponse(
        Long patronId,
        long unpaidCount,
        long totalUnpaidAmount
) {
}
