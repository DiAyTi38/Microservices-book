package com.pandora.borrowing.client.dto;

import java.time.LocalDate;

public record SettleReturnRequest(
        Long loanId,
        Long patronId,
        String cardNumber,
        String patronName,
        String patronEmail,
        String bookTitle,
        String copyBarcode,
        LocalDate dueDate,
        LocalDate returnedDate
) {
}
