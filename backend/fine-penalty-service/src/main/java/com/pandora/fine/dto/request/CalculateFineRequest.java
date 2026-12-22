package com.pandora.fine.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record CalculateFineRequest(
        @NotNull LocalDate dueDate,
        LocalDate referenceDate
) {
}
