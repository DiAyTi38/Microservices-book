package com.pandora.borrowing.client.dto;

import java.time.LocalDate;

public record CardValidationResponse(
        boolean valid,
        String cardNumber,
        Long patronId,
        String fullName,
        String email,
        String status,
        LocalDate expiryDate,
        String lockReason
) {
}
