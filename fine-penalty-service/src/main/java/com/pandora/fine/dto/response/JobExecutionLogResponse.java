package com.pandora.fine.dto.response;

import com.pandora.fine.entity.JobExecutionLog;
import com.pandora.fine.enums.JobStatus;
import com.pandora.fine.enums.JobTriggerType;

import java.time.OffsetDateTime;

public record JobExecutionLogResponse(
        Long id,
        String jobName,
        JobTriggerType triggerType,
        Integer scannedCount,
        Integer affectedCount,
        Long durationMs,
        JobStatus status,
        String message,
        OffsetDateTime executedAt
) {
    public static JobExecutionLogResponse from(JobExecutionLog log) {
        return new JobExecutionLogResponse(
                log.getId(),
                log.getJobName(),
                log.getTriggerType(),
                log.getScannedCount(),
                log.getAffectedCount(),
                log.getDurationMs(),
                log.getStatus(),
                log.getMessage(),
                log.getExecutedAt()
        );
    }
}
