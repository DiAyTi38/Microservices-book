package com.pandora.borrowing.client.dto;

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
