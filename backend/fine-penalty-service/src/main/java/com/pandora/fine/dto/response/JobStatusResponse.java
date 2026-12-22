package com.pandora.fine.dto.response;

public record JobStatusResponse(
        String jobName,
        String cronExpression,
        String timezone,
        boolean running,
        JobExecutionLogResponse lastExecution
) {
}
