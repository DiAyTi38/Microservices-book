package com.pandora.fine.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record SettleLostRequest(
        @NotNull Long loanId,
        @NotNull Long patronId,
        @NotBlank String cardNumber,
        @NotBlank String patronName,
        String patronEmail,
        @NotBlank String bookTitle,
        @NotBlank String copyBarcode,
        @NotNull LocalDate dueDate,
        @NotNull LocalDate lostDate,
        @NotNull @Min(0) Long replacementFee
) {
}
