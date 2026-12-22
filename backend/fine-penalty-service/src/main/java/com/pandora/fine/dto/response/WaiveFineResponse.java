package com.pandora.fine.dto.response;

public record WaiveFineResponse(
        FineResponse fine,
        long remainingUnpaidCount,
        boolean cardUnlocked,
        String unlockNote
) {
}
