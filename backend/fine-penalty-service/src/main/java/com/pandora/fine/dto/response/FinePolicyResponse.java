package com.pandora.fine.dto.response;

public record FinePolicyResponse(
        int gracePeriodDays,
        int cardLockThresholdDays,
        long dailyRate,
        int maxFineDays,
        long maxFineCap
) {
}
