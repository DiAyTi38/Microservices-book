package com.pandora.borrowing.dto.response;

import java.time.LocalDate;

public record PatronLoanSummaryResponse(
        Long patronId,
        int activeLoansCount,
        int maxActiveLoans,
        LocalDate nearestDueDate,
        Long daysUntilNearestDue,
        int graceCount,
        int overdueCount
) {
}
