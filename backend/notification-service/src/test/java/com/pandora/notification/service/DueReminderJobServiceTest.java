package com.pandora.notification.service;

import com.pandora.notification.client.BorrowingClient;
import com.pandora.notification.client.dto.DueSoonLoanDto;
import com.pandora.notification.common.exception.JobAlreadyRunningException;
import com.pandora.notification.dto.DueReminderJobRunResponse;
import com.pandora.notification.dto.NotificationResponse;
import com.pandora.notification.dto.SendNotificationRequest;
import com.pandora.notification.entity.JobExecutionLog;
import com.pandora.notification.enums.JobExecutionStatus;
import com.pandora.notification.enums.JobTriggerType;
import com.pandora.notification.enums.NotificationChannel;
import com.pandora.notification.enums.NotificationStatus;
import com.pandora.notification.enums.NotificationType;
import com.pandora.notification.repository.JobExecutionLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DueReminderJobServiceTest {

    @Mock
    private BorrowingClient borrowingClient;
    @Mock
    private NotificationService notificationService;
    @Mock
    private JobExecutionLogRepository jobExecutionLogRepository;

    private DueReminderJobService jobService;

    @BeforeEach
    void setUp() {
        jobService = new DueReminderJobService(borrowingClient, notificationService, jobExecutionLogRepository);
        ReflectionTestUtils.setField(jobService, "dueReminderDays", 2);
        lenient().when(jobExecutionLogRepository.save(any(JobExecutionLog.class))).thenAnswer(inv -> {
            JobExecutionLog log = inv.getArgument(0);
            log.setId(100L);
            return log;
        });
    }

    @Test
    void dispatchesDueSoonLoansAndRecordsSuccessLog() {
        DueSoonLoanDto loan = new DueSoonLoanDto(
                2L, 3L, "PDR-2026-0002", "Reader 2", "reader2@pandora.local",
                2L, "BC-0003", "Clean Code",
                LocalDate.now().minusDays(12), LocalDate.now().plusDays(2), 0L
        );
        when(borrowingClient.getDueSoonLoans(2)).thenReturn(List.of(loan));
        when(notificationService.send(any(SendNotificationRequest.class))).thenReturn(
                new NotificationResponse(
                        1L, 3L, "reader2@pandora.local", NotificationType.DUE_REMINDER,
                        NotificationChannel.BOTH, "Title", "Content", 2L,
                        "DUE_REMINDER:LOAN_2:2026-12-15", NotificationStatus.SENT, false,
                        null, OffsetDateTime.now(), OffsetDateTime.now(), false
                )
        );

        DueReminderJobRunResponse result = jobService.runDueDateReminders(JobTriggerType.MANUAL);

        assertThat(result.status()).isEqualTo(JobExecutionStatus.SUCCESS);
        assertThat(result.scannedCount()).isEqualTo(1);
        assertThat(result.sentCount()).isEqualTo(1);
        assertThat(result.skippedCount()).isZero();
        assertThat(result.failedCount()).isZero();

        ArgumentCaptor<SendNotificationRequest> captor = ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(notificationService).send(captor.capture());
        assertThat(captor.getValue().dedupKey()).startsWith("DUE_REMINDER:LOAN_2:");
        assertThat(captor.getValue().type()).isEqualTo(NotificationType.DUE_REMINDER);
        assertThat(captor.getValue().channel()).isEqualTo(NotificationChannel.BOTH);
    }

    @Test
    void logsFailedJobWhenBorrowingServiceIsUnreachable() {
        when(borrowingClient.getDueSoonLoans(2)).thenThrow(new RuntimeException("Connection refused 8083"));

        DueReminderJobRunResponse result = jobService.runDueDateReminders(JobTriggerType.SCHEDULED);

        assertThat(result.status()).isEqualTo(JobExecutionStatus.FAILED);
        assertThat(result.scannedCount()).isZero();
        assertThat(result.message()).contains("Connection refused 8083");
    }

    @Test
    void isolatesIndividualLoanFailureAndMarksPartialFailure() {
        DueSoonLoanDto loan1 = new DueSoonLoanDto(
                2L, 3L, "PDR-2026-0002", "Reader 2", "reader2@pandora.local",
                2L, "BC-0003", "Clean Code",
                LocalDate.now().minusDays(12), LocalDate.now().plusDays(2), 0L
        );
        DueSoonLoanDto loan2 = new DueSoonLoanDto(
                9L, 6L, "PDR-2026-0005", "Reader 5", "reader5@pandora.local",
                5L, "BC-0009", "Microservices Patterns",
                LocalDate.now().minusDays(12), LocalDate.now().plusDays(2), 0L
        );
        when(borrowingClient.getDueSoonLoans(2)).thenReturn(List.of(loan1, loan2));
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenReturn(new NotificationResponse(
                        1L, 3L, "reader2@pandora.local", NotificationType.DUE_REMINDER,
                        NotificationChannel.BOTH, "Title", "Content", 2L,
                        "k1", NotificationStatus.SENT, false, null,
                        OffsetDateTime.now(), OffsetDateTime.now(), false))
                .thenReturn(new NotificationResponse(
                        2L, 6L, "reader5@pandora.local", NotificationType.DUE_REMINDER,
                        NotificationChannel.BOTH, "Title", "Content", 9L,
                        "k2", NotificationStatus.FAILED, false, "SMTP timeout",
                        null, OffsetDateTime.now(), false));

        DueReminderJobRunResponse result = jobService.runDueDateReminders(JobTriggerType.MANUAL);

        assertThat(result.status()).isEqualTo(JobExecutionStatus.PARTIAL_FAILURE);
        assertThat(result.scannedCount()).isEqualTo(2);
        assertThat(result.sentCount()).isEqualTo(1);
        assertThat(result.failedCount()).isEqualTo(1);
    }

    @Test
    void manualTriggerThrows409ConflictWhenJobIsAlreadyRunning() {
        AtomicBoolean runningFlag = (AtomicBoolean) ReflectionTestUtils.getField(jobService, "running");
        assertThat(runningFlag).isNotNull();
        runningFlag.set(true);

        assertThatThrownBy(() -> jobService.runDueDateReminders(JobTriggerType.MANUAL))
                .isInstanceOf(JobAlreadyRunningException.class)
                .extracting("errorCode")
                .isEqualTo("JOB_ALREADY_RUNNING");
    }
}
