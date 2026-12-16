package com.pandora.borrowing.dto.response;

import com.pandora.borrowing.domain.enums.LoanEffectiveState;
import com.pandora.borrowing.domain.enums.LoanStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record LoanResponse(
        Long id,
        Long patronId,
        String cardNumber,
        String patronName,
        String patronEmail,
        Long bookId,
        String copyBarcode,
        String bookTitle,
        LoanStatus status,
        LoanEffectiveState effectiveState,
        LocalDate loanDate,
        LocalDate dueDate,
        OffsetDateTime returnedAt,
        int renewalCount,
        int maxRenewals,
        long daysLate,
        long estimatedFineAmount,
        boolean canRenew,
        String librarianUsername,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
