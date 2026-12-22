package com.pandora.catalog.dto.response;

import java.time.OffsetDateTime;

public record BookResponse(
        Long id,
        String isbn,
        String title,
        String subtitle,
        Long authorId,
        String authorName,
        Long categoryId,
        String categoryName,
        String categorySlug,
        String publisher,
        Integer publishedYear,
        String ddcCode,
        String shelfLocation,
        String description,
        String coverImageUrl,
        boolean featured,
        long totalCopies,
        long availableCopies,
        long borrowedCopies,
        long heldCopies,
        boolean reservable,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
