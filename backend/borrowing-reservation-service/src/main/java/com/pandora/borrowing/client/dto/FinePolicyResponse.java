package com.pandora.borrowing.client.dto;

public record FinePolicyResponse(
        int gracePeriodDays,
        int cardLockThresholdDays,
        long dailyRate,
        int maxFineDays,
        long maxFineCap
) {
}
