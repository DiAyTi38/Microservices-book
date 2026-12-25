package com.pandora.fine.dto.response;

public record RevertSettlementResponse(
        Long loanId,
        Long fineId,
        String outcome,
        boolean cardUnlocked
) {
}
