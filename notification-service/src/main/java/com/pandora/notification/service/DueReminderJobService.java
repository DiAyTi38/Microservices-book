package com.pandora.notification.service;

import com.pandora.notification.client.BorrowingClient;
import com.pandora.notification.client.dto.DueSoonLoanDto;
import com.pandora.notification.common.TimeConstants;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class DueReminderJobService {

    public static final String JOB_NAME = "DUE_DATE_REMINDER_DISPATCHER";

    private final BorrowingClient borrowingClient;
    private final NotificationService notificationService;
    private final JobExecutionLogRepository jobExecutionLogRepository;

    private final AtomicBoolean running = new AtomicBoolean(false);

    @Value("${app.scheduler.due-reminder-days:2}")
    private int dueReminderDays;

    public boolean isRunning() {
        return running.get();
    }

    public DueReminderJobRunResponse runDueDateReminders(JobTriggerType triggerType) {
        if (!running.compareAndSet(false, true)) {
            if (triggerType == JobTriggerType.MANUAL) {
                throw new JobAlreadyRunningException(
                        "JOB_ALREADY_RUNNING",
                        "Due-date reminder dispatcher job is currently running"
                );
            }
            log.warn("[{}] Skipping scheduled run because an execution is already in progress", JOB_NAME);
            return new DueReminderJobRunResponse(
                    null,
                    JOB_NAME,
                    triggerType,
                    0, 0, 0, 0,
                    0L,
                    JobExecutionStatus.SUCCESS,
                    "Skipped overlapping scheduled execution",
                    OffsetDateTime.now(TimeConstants.VN_ZONE)
            );
        }

        try {
            return executeReminderRun(triggerType);
        } finally {
            running.set(false);
        }
    }

    private DueReminderJobRunResponse executeReminderRun(JobTriggerType triggerType) {
        long startNanos = System.nanoTime();
        LocalDate todayVn = LocalDate.now(TimeConstants.VN_ZONE);

        List<DueSoonLoanDto> dueSoonLoans;
        try {
            List<DueSoonLoanDto> fetched = borrowingClient.getDueSoonLoans(dueReminderDays);
            dueSoonLoans = fetched != null ? fetched : List.of();
        } catch (Exception ex) {
            long durationMs = elapsedMs(startNanos);
            String errorMsg = "Failed to fetch due-soon loans from borrowing-reservation-service: " + ex.getMessage();
            log.error("[{}] {}", JOB_NAME, errorMsg, ex);
            JobExecutionLog savedLog = saveJobLog(
                    triggerType, 0, 0, durationMs, JobExecutionStatus.FAILED, errorMsg);
            return new DueReminderJobRunResponse(
                    savedLog.getId(),
                    savedLog.getJobName(),
                    savedLog.getTriggerType(),
                    0, 0, 0, 0,
                    durationMs,
                    savedLog.getStatus(),
                    savedLog.getMessage(),
                    savedLog.getExecutedAt()
            );
        }

        int scannedCount = dueSoonLoans.size();
        int sentCount = 0;
        int skippedCount = 0;
        int failedCount = 0;

        for (DueSoonLoanDto loan : dueSoonLoans) {
            try {
                if (loan == null || loan.loanId() == null || loan.patronId() == null) {
                    failedCount++;
                    log.warn("[{}] Skipping malformed due-soon loan record: {}", JOB_NAME, loan);
                    continue;
                }

                String dedupKey = buildDueReminderDedupKey(loan.loanId(), todayVn);
                Map<String, Object> variables = new HashMap<>();
                variables.put("loanId", loan.loanId());
                variables.put("cardNumber", loan.cardNumber());
                variables.put("recipientName", loan.patronName());
                variables.put("bookTitle", loan.bookTitle());
                variables.put("copyBarcode", loan.copyBarcode());
                variables.put("loanDate", loan.loanDate() != null ? loan.loanDate().toString() : "N/A");
                variables.put("dueDate", loan.dueDate() != null ? loan.dueDate().toString() : "N/A");
                variables.put("daysRemaining", dueReminderDays);

                SendNotificationRequest request = new SendNotificationRequest(
                        loan.patronId(),
                        loan.patronEmail(),
                        loan.patronName(),
                        NotificationType.DUE_REMINDER,
                        NotificationChannel.BOTH,
                        null,
                        null,
                        loan.loanId(),
                        dedupKey,
                        variables
                );

                NotificationResponse response = notificationService.send(request);
                if (response.deduplicated()) {
                    skippedCount++;
                } else if (response.status() == NotificationStatus.SENT) {
                    sentCount++;
                } else {
                    failedCount++;
                }
            } catch (Exception ex) {
                failedCount++;
                log.error("[{}] Unexpected error processing loanId={}: {}",
                        JOB_NAME, loan != null ? loan.loanId() : null, ex.getMessage(), ex);
            }
        }

        long durationMs = elapsedMs(startNanos);
        JobExecutionStatus status = resolveJobStatus(scannedCount, sentCount, skippedCount, failedCount);
        String summary = String.format(
                "Scanned %d due-soon loan(s) (days=%d): %d sent, %d skipped (dedup), %d failed.",
                scannedCount, dueReminderDays, sentCount, skippedCount, failedCount
        );
        log.info("[{}] trigger={} status={} duration={}ms — {}",
                JOB_NAME, triggerType, status, durationMs, summary);

        JobExecutionLog savedLog = saveJobLog(
                triggerType, scannedCount, sentCount, durationMs, status, summary);

        return new DueReminderJobRunResponse(
                savedLog.getId(),
                savedLog.getJobName(),
                savedLog.getTriggerType(),
                scannedCount,
                sentCount,
                skippedCount,
                failedCount,
                durationMs,
                savedLog.getStatus(),
                savedLog.getMessage(),
                savedLog.getExecutedAt()
        );
    }

    public static String buildDueReminderDedupKey(Long loanId, LocalDate date) {
        return "DUE_REMINDER:LOAN_" + loanId + ":" + date;
    }

    private JobExecutionStatus resolveJobStatus(int scanned, int sent, int skipped, int failed) {
        if (failed == 0) {
            return JobExecutionStatus.SUCCESS;
        }
        if (sent > 0 || skipped > 0) {
            return JobExecutionStatus.PARTIAL_FAILURE;
        }
        return scanned > 0 ? JobExecutionStatus.FAILED : JobExecutionStatus.SUCCESS;
    }

    private JobExecutionLog saveJobLog(
            JobTriggerType triggerType,
            int scannedCount,
            int affectedCount,
            long durationMs,
            JobExecutionStatus status,
            String message) {
        JobExecutionLog logEntity = JobExecutionLog.builder()
                .jobName(JOB_NAME)
                .triggerType(triggerType)
                .scannedCount(scannedCount)
                .affectedCount(affectedCount)
                .durationMs(durationMs)
                .status(status)
                .message(message)
                .executedAt(OffsetDateTime.now(TimeConstants.VN_ZONE))
                .build();
        return jobExecutionLogRepository.save(logEntity);
    }

    private long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
