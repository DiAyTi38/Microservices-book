package com.pandora.catalog.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record BookCopyResponse(
        Long copyId,
        String barcode,
        Long bookId,
        String isbn,
        String title,
        String status,
        String shelfLocation,
        String conditionNote,
        LocalDate acquiredDate,
        OffsetDateTime updatedAt
) {
}
