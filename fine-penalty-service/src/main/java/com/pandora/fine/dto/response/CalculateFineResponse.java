package com.pandora.fine.dto.response;

import java.time.LocalDate;

public record CalculateFineResponse(
        LocalDate dueDate,
        LocalDate referenceDate,
        int daysLate,
        String effectiveState,
        int billableDays,
        long dailyRate,
        long amount,
        boolean cardLockRequired
) {
}
