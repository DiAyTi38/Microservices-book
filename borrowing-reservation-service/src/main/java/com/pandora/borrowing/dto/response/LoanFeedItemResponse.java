package com.pandora.borrowing.dto.response;

import java.time.LocalDate;

/**
 * Shared snapshot feed item consumed by S4 (GET /api/loans/overdue)
 * and S5 (GET /api/loans/due-soon) per Spec v1.1 Section 7.
 */
public record LoanFeedItemResponse(
        Long loanId,
        Long patronId,
        String cardNumber,
        String patronName,
        String patronEmail,
        Long bookId,
        String copyBarcode,
        String bookTitle,
        LocalDate loanDate,
        LocalDate dueDate,
        long daysLate
) {
}
