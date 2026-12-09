package com.pandora.identity.dto;

import com.pandora.identity.domain.CardStatus;

import java.time.LocalDate;

public record CardValidationResponse(
        boolean valid,
        String cardNumber,
        Long patronId,
        String fullName,
        String username,
        String email,
        CardStatus status,
        LocalDate issuedDate,
        LocalDate expiryDate,
        String lockReason
) {
}
