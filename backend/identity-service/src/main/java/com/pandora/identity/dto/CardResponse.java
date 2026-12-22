package com.pandora.identity.dto;

import com.pandora.identity.domain.CardStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record CardResponse(
        Long id,
        String cardNumber,
        Long patronId,
        String fullName,
        String email,
        CardStatus status,
        LocalDate issuedDate,
        LocalDate expiryDate,
        String lockReason,
        OffsetDateTime updatedAt
) {
}
