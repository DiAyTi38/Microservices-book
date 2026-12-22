package com.pandora.borrowing.client.dto;

public record SettleReturnResponse(
        Long fineId,
        Long loanId,
        long daysLate,
        long amount,
        String status
) {
}
