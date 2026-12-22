package com.pandora.fine.dto.response;

public record DashboardStatsResponse(
        long totalUnpaidAmount,
        long unpaidFineCount,
        long delinquentPatronCount,
        long totalCollectedToday,
        long paymentsTodayCount,
        long totalCollectedAllTime,
        long waivedFineCount,
        JobExecutionLogResponse lastScanJob
) {
}
