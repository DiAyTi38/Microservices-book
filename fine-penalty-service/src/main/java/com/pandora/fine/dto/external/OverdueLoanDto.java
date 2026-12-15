package com.pandora.fine.dto.external;

import java.time.LocalDate;

public record OverdueLoanDto(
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
        Integer daysLate
) {
}
