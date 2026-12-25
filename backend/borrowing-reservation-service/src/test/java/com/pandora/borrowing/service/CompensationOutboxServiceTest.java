package com.pandora.borrowing.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.borrowing.client.CatalogClient;
import com.pandora.borrowing.client.FineClient;
import com.pandora.borrowing.client.IdentityClient;
import com.pandora.borrowing.client.NotificationClient;
import com.pandora.borrowing.client.dto.CopyDetailResponse;
import com.pandora.borrowing.client.dto.RevertSettlementResponse;
import com.pandora.borrowing.client.dto.UpdateCopyStatusRequest;
import com.pandora.borrowing.config.TimeConfig;
import com.pandora.borrowing.domain.entity.CompensationTask;
import com.pandora.borrowing.domain.enums.CompensationTaskStatus;
import com.pandora.borrowing.domain.enums.CompensationTaskType;
import com.pandora.borrowing.exception.DownstreamServiceException;
import com.pandora.borrowing.repository.CompensationTaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompensationOutboxServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-15T03:00:00Z"),
            TimeConfig.VN_ZONE
    );

    @Mock
    private CompensationTaskRepository repository;
    @Mock
    private IdentityClient identityClient;
    @Mock
    private CatalogClient catalogClient;
    @Mock
    private FineClient fineClient;
    @Mock
    private NotificationClient notificationClient;

    private CompensationOutboxService service;

    @BeforeEach
    void setUp() {
        DownstreamGateway gateway = new DownstreamGateway(identityClient, catalogClient, fineClient, notificationClient);
        service = new CompensationOutboxService(repository, gateway, new ObjectMapper(), FIXED_CLOCK);
    }

    @Test
    void processDueTasksCompletesFineRevertTask() {
        CompensationTask task = CompensationTask.builder()
                .id(1L)
                .taskType(CompensationTaskType.FINE_SETTLEMENT_REVERT)
                .referenceKey("LOAN_4")
                .payloadJson("{\"loanId\":4}")
                .status(CompensationTaskStatus.PENDING)
                .attempts(0)
                .maxAttempts(10)
                .nextRetryAt(OffsetDateTime.now(FIXED_CLOCK).minusSeconds(5))
                .build();

        when(repository.findTop20ByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
                eq(CompensationTaskStatus.PENDING), any()))
                .thenReturn(List.of(task));
        when(fineClient.revertSettlement(4L))
                .thenReturn(new RevertSettlementResponse(4L, 1L, "REVERTED_RETURNED_DATE", false));

        int processed = service.processDueTasks();

        assertThat(processed).isEqualTo(1);
        assertThat(task.getStatus()).isEqualTo(CompensationTaskStatus.COMPLETED);
        assertThat(task.getAttempts()).isEqualTo(1);
        assertThat(task.getLastError()).isNull();
        verify(repository).save(task);
    }

    @Test
    void processDueTasksTreatsCopyAlreadyInTargetStatusAsIdempotentSuccess() {
        CompensationTask task = CompensationTask.builder()
                .id(2L)
                .taskType(CompensationTaskType.CATALOG_COPY_ROLLBACK)
                .referenceKey("BC-0009")
                .payloadJson("{\"copyBarcode\":\"BC-0009\",\"expectedCurrentStatus\":\"BORROWED\",\"targetStatus\":\"AVAILABLE\"}")
                .status(CompensationTaskStatus.PENDING)
                .attempts(1)
                .maxAttempts(10)
                .nextRetryAt(OffsetDateTime.now(FIXED_CLOCK).minusSeconds(1))
                .build();

        when(repository.findTop20ByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
                eq(CompensationTaskStatus.PENDING), any()))
                .thenReturn(List.of(task));
        when(catalogClient.updateCopyStatus("BC-0009", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE")))
                .thenThrow(new DownstreamServiceException("CatalogClient", 409, "COPY_STATUS_CONFLICT", "Already AVAILABLE"));
        when(catalogClient.getCopyByBarcode("BC-0009")).thenReturn(new CopyDetailResponse(
                9L, "BC-0009", 5L, "9781617294945", "Microservices Patterns", "AVAILABLE", "Shelf 03"
        ));

        service.processDueTasks();

        assertThat(task.getStatus()).isEqualTo(CompensationTaskStatus.COMPLETED);
        assertThat(task.getLastError()).isNull();
    }

    @Test
    void processDueTasksMovesTaskToDeadLetterAfterMaxAttemptsExhausted() {
        CompensationTask task = CompensationTask.builder()
                .id(3L)
                .taskType(CompensationTaskType.FINE_SETTLEMENT_REVERT)
                .referenceKey("LOAN_9")
                .payloadJson("{\"loanId\":9}")
                .status(CompensationTaskStatus.PENDING)
                .attempts(9)
                .maxAttempts(10)
                .nextRetryAt(OffsetDateTime.now(FIXED_CLOCK).minusSeconds(1))
                .build();

        when(repository.findTop20ByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
                eq(CompensationTaskStatus.PENDING), any()))
                .thenReturn(List.of(task));
        when(fineClient.revertSettlement(9L))
                .thenThrow(new DownstreamServiceException("FineClient", 503, "DOWN", "S4 down"));

        service.processDueTasks();

        assertThat(task.getStatus()).isEqualTo(CompensationTaskStatus.DEAD_LETTER);
        assertThat(task.getAttempts()).isEqualTo(10);
        assertThat(task.getLastError()).isNotBlank();
    }
}
