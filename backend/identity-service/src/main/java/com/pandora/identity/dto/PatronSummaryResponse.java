package com.pandora.identity.dto;

import com.pandora.identity.domain.CardStatus;

import java.time.LocalDate;

public record PatronSummaryResponse(
        Long patronId,
        String username,
        String fullName,
        String email,
        String phone,
        String cardNumber,
        CardStatus cardStatus,
        LocalDate issuedDate,
        LocalDate expiryDate,
        String lockReason
) {
}
