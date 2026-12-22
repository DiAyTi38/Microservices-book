package com.pandora.catalog.dto.response;

public record CopyDetailResponse(
        Long copyId,
        String barcode,
        Long bookId,
        String isbn,
        String title,
        String status,
        String shelfLocation
) {
}
