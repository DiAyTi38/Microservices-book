package com.pandora.borrowing.client.dto;

public record RevertSettlementResponse(
        Long loanId,
        Long fineId,
        String outcome,
        boolean cardUnlocked
) {
}
