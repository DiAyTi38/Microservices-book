package com.pandora.notification.client.dto;

import java.time.LocalDate;

public record DueSoonLoanDto(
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
        Long daysLate
) {
}
