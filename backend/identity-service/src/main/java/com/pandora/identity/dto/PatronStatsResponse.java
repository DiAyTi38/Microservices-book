package com.pandora.identity.dto;

public record PatronStatsResponse(
        long totalPatrons,
        long activeCards,
        long lockedCards,
        long expiredCards
) {
}
