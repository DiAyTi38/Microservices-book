package com.pandora.notification.dto;

import com.pandora.notification.enums.JobExecutionStatus;
import com.pandora.notification.enums.JobTriggerType;

import java.time.OffsetDateTime;

public record DueReminderJobRunResponse(
        Long jobLogId,
        String jobName,
        JobTriggerType triggerType,
        int scannedCount,
        int sentCount,
        int skippedCount,
        int failedCount,
        long durationMs,
        JobExecutionStatus status,
        String message,
        OffsetDateTime executedAt
) {
}
