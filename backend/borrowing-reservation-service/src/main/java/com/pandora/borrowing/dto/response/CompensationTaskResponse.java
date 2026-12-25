package com.pandora.borrowing.dto.response;

import com.pandora.borrowing.domain.entity.CompensationTask;
import com.pandora.borrowing.domain.enums.CompensationTaskStatus;
import com.pandora.borrowing.domain.enums.CompensationTaskType;

import java.time.OffsetDateTime;

public record CompensationTaskResponse(
        Long id,
        CompensationTaskType taskType,
        String referenceKey,
        String payloadJson,
        CompensationTaskStatus status,
        int attempts,
        int maxAttempts,
        OffsetDateTime nextRetryAt,
        String lastError,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static CompensationTaskResponse from(CompensationTask task) {
        return new CompensationTaskResponse(
                task.getId(),
                task.getTaskType(),
                task.getReferenceKey(),
                task.getPayloadJson(),
                task.getStatus(),
                task.getAttempts(),
                task.getMaxAttempts(),
                task.getNextRetryAt(),
                task.getLastError(),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }
}
