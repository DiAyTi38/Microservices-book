package com.pandora.fine.dto.response;

public record SettleReturnResponse(
        Long fineId,
        Long loanId,
        int daysLate,
        long amount,
        String status
) {
}
