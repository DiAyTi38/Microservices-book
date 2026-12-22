package com.pandora.catalog.dto.response;

public record CatalogStatsResponse(
        long totalTitles,
        long totalCopies,
        long availableCopies,
        long borrowedCopies,
        long heldCopies,
        long maintenanceCopies,
        long lostCopies,
        long outOfStockTitles
) {
}
