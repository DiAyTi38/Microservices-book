package com.pandora.fine.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record SettleReturnRequest(
        @NotNull Long loanId,
        @NotNull Long patronId,
        @NotBlank String cardNumber,
        @NotBlank String patronName,
        String patronEmail,
        @NotBlank String bookTitle,
        @NotBlank String copyBarcode,
        @NotNull LocalDate dueDate,
        @NotNull LocalDate returnedDate
) {
}
