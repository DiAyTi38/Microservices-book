package com.pandora.notification.dto;

import com.pandora.notification.entity.JobExecutionLog;
import com.pandora.notification.enums.JobExecutionStatus;
import com.pandora.notification.enums.JobTriggerType;

import java.time.OffsetDateTime;

public record JobExecutionLogResponse(
        Long id,
        String jobName,
        JobTriggerType triggerType,
        int scannedCount,
        int affectedCount,
        long durationMs,
        JobExecutionStatus status,
        String message,
        OffsetDateTime executedAt
) {
    public static JobExecutionLogResponse from(JobExecutionLog entity) {
        return new JobExecutionLogResponse(
                entity.getId(),
                entity.getJobName(),
                entity.getTriggerType(),
                entity.getScannedCount(),
                entity.getAffectedCount(),
                entity.getDurationMs(),
                entity.getStatus(),
                entity.getMessage(),
                entity.getExecutedAt()
        );
    }
}
