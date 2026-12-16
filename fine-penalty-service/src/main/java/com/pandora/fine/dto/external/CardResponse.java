package com.pandora.fine.dto.external;

import java.time.LocalDate;

public record CardResponse(
        Long id,
        String cardNumber,
        Long userId,
        String status,
        LocalDate issuedDate,
        LocalDate expiryDate,
        String lockReason
) {
}
