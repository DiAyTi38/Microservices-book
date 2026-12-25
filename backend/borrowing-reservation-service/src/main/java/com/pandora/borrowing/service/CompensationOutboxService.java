package com.pandora.borrowing.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.borrowing.client.dto.CopyDetailResponse;
import com.pandora.borrowing.domain.entity.CompensationTask;
import com.pandora.borrowing.domain.enums.CompensationTaskStatus;
import com.pandora.borrowing.domain.enums.CompensationTaskType;
import com.pandora.borrowing.dto.response.CompensationTaskResponse;
import com.pandora.borrowing.exception.BusinessException;
import com.pandora.borrowing.repository.CompensationTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Persists failed S2/S4 saga compensations into the compensation_tasks outbox table and retries them
 * with exponential backoff so ghost copies or orphaned settlements never remain silently logged (M1, M2).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CompensationOutboxService {

    private static final int DEFAULT_MAX_ATTEMPTS = 10;
    private static final long BASE_RETRY_SECONDS = 30L;
    private static final long MAX_RETRY_SECONDS = 3600L;

    private final CompensationTaskRepository compensationTaskRepository;
    private final DownstreamGateway downstreamGateway;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enqueueCopyRollback(
            String copyBarcode,
            String expectedCurrentStatus,
            String targetStatus,
            String errorMessage
    ) {
        try {
            String payload = objectMapper.writeValueAsString(
                    new CopyRollbackPayload(copyBarcode, expectedCurrentStatus, targetStatus)
            );
            OffsetDateTime now = OffsetDateTime.now(clock);
            CompensationTask task = CompensationTask.builder()
                    .taskType(CompensationTaskType.CATALOG_COPY_ROLLBACK)
                    .referenceKey(copyBarcode)
                    .payloadJson(payload)
                    .status(CompensationTaskStatus.PENDING)
                    .attempts(0)
                    .maxAttempts(DEFAULT_MAX_ATTEMPTS)
                    .nextRetryAt(now.plusSeconds(BASE_RETRY_SECONDS))
                    .lastError(truncate(errorMessage))
                    .build();
            compensationTaskRepository.save(task);
            log.warn("Enqueued CATALOG_COPY_ROLLBACK compensation task for copy {} ({} -> {})",
                    copyBarcode, expectedCurrentStatus, targetStatus);
        } catch (Exception ex) {
            log.error("CRITICAL: Failed to persist CATALOG_COPY_ROLLBACK outbox task for copy {}: {}",
                    copyBarcode, ex.getMessage(), ex);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enqueueFineRevert(Long loanId, String errorMessage) {
        try {
            String payload = objectMapper.writeValueAsString(new FineRevertPayload(loanId));
            OffsetDateTime now = OffsetDateTime.now(clock);
            CompensationTask task = CompensationTask.builder()
                    .taskType(CompensationTaskType.FINE_SETTLEMENT_REVERT)
                    .referenceKey("LOAN_" + loanId)
                    .payloadJson(payload)
                    .status(CompensationTaskStatus.PENDING)
                    .attempts(0)
                    .maxAttempts(DEFAULT_MAX_ATTEMPTS)
                    .nextRetryAt(now.plusSeconds(BASE_RETRY_SECONDS))
                    .lastError(truncate(errorMessage))
                    .build();
            compensationTaskRepository.save(task);
            log.warn("Enqueued FINE_SETTLEMENT_REVERT compensation task for loan {}", loanId);
        } catch (Exception ex) {
            log.error("CRITICAL: Failed to persist FINE_SETTLEMENT_REVERT outbox task for loan {}: {}",
                    loanId, ex.getMessage(), ex);
        }
    }

    public int processDueTasks() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<CompensationTask> dueTasks = compensationTaskRepository
                .findTop20ByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
                        CompensationTaskStatus.PENDING,
                        now
                );
        int processed = 0;
        for (CompensationTask task : dueTasks) {
            executeSingleTask(task);
            processed++;
        }
        return processed;
    }

    public int retryAllUnresolvedNow() {
        List<CompensationTask> unresolved = compensationTaskRepository.findByStatusInOrderByCreatedAtDesc(
                List.of(CompensationTaskStatus.PENDING, CompensationTaskStatus.DEAD_LETTER)
        );
        int processed = 0;
        for (CompensationTask task : unresolved) {
            if (task.getStatus() == CompensationTaskStatus.DEAD_LETTER) {
                task.setStatus(CompensationTaskStatus.PENDING);
                task.setAttempts(0);
            }
            executeSingleTask(task);
            processed++;
        }
        return processed;
    }

    @Transactional(readOnly = true)
    public List<CompensationTaskResponse> listUnresolvedTasks() {
        return compensationTaskRepository.findByStatusInOrderByCreatedAtDesc(
                        List.of(CompensationTaskStatus.PENDING, CompensationTaskStatus.DEAD_LETTER)
                ).stream()
                .map(CompensationTaskResponse::from)
                .toList();
    }

    private void executeSingleTask(CompensationTask task) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        task.setAttempts(task.getAttempts() + 1);
        try {
            if (task.getTaskType() == CompensationTaskType.CATALOG_COPY_ROLLBACK) {
                executeCopyRollback(task);
            } else if (task.getTaskType() == CompensationTaskType.FINE_SETTLEMENT_REVERT) {
                executeFineRevert(task);
            }
            task.setStatus(CompensationTaskStatus.COMPLETED);
            task.setLastError(null);
            compensationTaskRepository.save(task);
            log.info("Compensation task {} ({} / {}) COMPLETED on attempt {}",
                    task.getId(), task.getTaskType(), task.getReferenceKey(), task.getAttempts());
        } catch (Exception ex) {
            task.setLastError(truncate(ex.getMessage()));
            if (task.getAttempts() >= task.getMaxAttempts()) {
                task.setStatus(CompensationTaskStatus.DEAD_LETTER);
                log.error("Compensation task {} ({} / {}) exhausted {} attempts; moved to DEAD_LETTER: {}",
                        task.getId(), task.getTaskType(), task.getReferenceKey(), task.getMaxAttempts(), ex.getMessage());
            } else {
                long delaySeconds = Math.min(
                        MAX_RETRY_SECONDS,
                        BASE_RETRY_SECONDS * (1L << Math.min(task.getAttempts() - 1, 10))
                );
                task.setNextRetryAt(now.plusSeconds(delaySeconds));
                log.warn("Compensation task {} ({} / {}) failed attempt {}/{}; next retry in {}s: {}",
                        task.getId(), task.getTaskType(), task.getReferenceKey(),
                        task.getAttempts(), task.getMaxAttempts(), delaySeconds, ex.getMessage());
            }
            compensationTaskRepository.save(task);
        }
    }

    private void executeCopyRollback(CompensationTask task) throws JsonProcessingException {
        CopyRollbackPayload payload = objectMapper.readValue(task.getPayloadJson(), CopyRollbackPayload.class);
        try {
            downstreamGateway.updateCopyStatus(
                    payload.copyBarcode(),
                    payload.expectedCurrentStatus(),
                    payload.targetStatus()
            );
        } catch (BusinessException ex) {
            if ("COPY_STATUS_CONFLICT".equals(ex.getErrorCode())) {
                // Idempotency check: if copy is already in targetStatus, rollback already took effect
                CopyDetailResponse current = downstreamGateway.getCopyByBarcode(payload.copyBarcode());
                if (payload.targetStatus().equalsIgnoreCase(current.status())) {
                    log.info("Copy {} is already in target rollback status {}; marking task {} completed",
                            payload.copyBarcode(), payload.targetStatus(), task.getId());
                    return;
                }
            }
            throw ex;
        }
    }

    private void executeFineRevert(CompensationTask task) throws JsonProcessingException {
        FineRevertPayload payload = objectMapper.readValue(task.getPayloadJson(), FineRevertPayload.class);
        downstreamGateway.revertFineSettlement(payload.loanId());
    }

    private String truncate(String msg) {
        if (msg == null) {
            return null;
        }
        return msg.length() > 1000 ? msg.substring(0, 1000) : msg;
    }

    public record CopyRollbackPayload(String copyBarcode, String expectedCurrentStatus, String targetStatus) {
    }

    public record FineRevertPayload(Long loanId) {
    }
}
