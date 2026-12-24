package com.pandora.fine.service;

import com.pandora.fine.common.PagedResponse;
import com.pandora.fine.common.TimeConstants;
import com.pandora.fine.config.FineProperties;
import com.pandora.fine.dto.external.NotificationSendRequest;
import com.pandora.fine.dto.external.OverdueLoanDto;
import com.pandora.fine.dto.response.JobExecutionLogResponse;
import com.pandora.fine.dto.response.JobStatusResponse;
import com.pandora.fine.entity.Fine;
import com.pandora.fine.entity.JobExecutionLog;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.FineType;
import com.pandora.fine.enums.JobStatus;
import com.pandora.fine.enums.JobTriggerType;
import com.pandora.fine.exception.ApiException;
import com.pandora.fine.integration.gateway.FineIntegrationGateway;
import com.pandora.fine.repository.FineRepository;
import com.pandora.fine.repository.JobExecutionLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class OverdueScanService {

    public static final String JOB_NAME = "OVERDUE_FINE_SCANNER";

    private final FineRepository fineRepository;
    private final JobExecutionLogRepository jobExecutionLogRepository;
    private final FineCalculator fineCalculator;
    private final FineIntegrationGateway integrationGateway;
    private final FineProperties fineProperties;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public boolean isRunning() {
        return running.get();
    }

    /**
     * Executes the idempotent overdue fine scan & card lock workflow.
     * Intentionally not wrapped in a single @Transactional so JobExecutionLog is always persisted
     * even if downstream services fail partway through.
     */
    public JobExecutionLogResponse runOverdueScan(JobTriggerType triggerType) {
        if (!running.compareAndSet(false, true)) {
            if (triggerType == JobTriggerType.MANUAL) {
                throw new ApiException(HttpStatus.CONFLICT, "JOB_ALREADY_RUNNING",
                        "Overdue fine scanner job is currently running");
            }
            log.warn("Skipping scheduled {} run because an execution is already in progress", JOB_NAME);
            return jobExecutionLogRepository.findFirstByJobNameOrderByExecutedAtDesc(JOB_NAME)
                    .map(JobExecutionLogResponse::from)
                    .orElse(null);
        }

        long startNanos = System.nanoTime();
        int scannedCount = 0;
        int affectedCount = 0;
        int cardLockFailures = 0;
        JobStatus status = JobStatus.SUCCESS;
        String message;

        try {
            List<OverdueLoanDto> overdueLoans = integrationGateway.fetchOverdueLoans(
                    fineProperties.getCardLockThresholdDays());
            scannedCount = overdueLoans.size();

            LocalDate today = TimeConstants.today();
            OffsetDateTime now = TimeConstants.now();
            Set<String> lockedCardsInRun = new HashSet<>();

            for (OverdueLoanDto loan : overdueLoans) {
                FineCalculator.CalculationResult calc = fineCalculator.calculate(loan.dueDate(), today);
                if (!calc.isFineable()) {
                    continue;
                }

                Fine existing = fineRepository.findByLoanId(loan.loanId()).orElse(null);
                if (existing != null) {
                    if (existing.getStatus() != FineStatus.UNPAID || existing.getReturnedDate() != null) {
                        continue;
                    }
                    existing.setDaysLate(calc.daysLate());
                    existing.setDailyRate(calc.dailyRate());
                    existing.setAmount(calc.amount());
                    existing.setLastCalculatedAt(now);
                    existing.setCardNumber(loan.cardNumber());
                    existing.setPatronName(loan.patronName());
                    existing.setPatronEmail(loan.patronEmail());
                    existing.setBookTitle(loan.bookTitle());
                    existing.setCopyBarcode(loan.copyBarcode());
                    fineRepository.save(existing);
                } else {
                    Fine created = Fine.builder()
                            .loanId(loan.loanId())
                            .patronId(loan.patronId())
                            .cardNumber(loan.cardNumber())
                            .patronName(loan.patronName())
                            .patronEmail(loan.patronEmail())
                            .bookTitle(loan.bookTitle())
                            .copyBarcode(loan.copyBarcode())
                            .dueDate(loan.dueDate())
                            .returnedDate(null)
                            .daysLate(calc.daysLate())
                            .dailyRate(calc.dailyRate())
                            .replacementFee(0L)
                            .amount(calc.amount())
                            .fineType(FineType.OVERDUE)
                            .status(FineStatus.UNPAID)
                            .lastCalculatedAt(now)
                            .build();
                    fineRepository.save(created);
                }

                affectedCount++;

                if (calc.cardLockRequired() && lockedCardsInRun.add(loan.cardNumber())) {
                    try {
                        integrationGateway.lockCardForOverdue(loan.cardNumber());
                    } catch (Exception ex) {
                        cardLockFailures++;
                        log.warn("Failed to lock card {} for overdue loan {}: {}",
                                loan.cardNumber(), loan.loanId(), ex.getMessage());
                    }
                }

                sendOverdueLockNoticeBestEffort(loan, calc);
            }

            if (cardLockFailures > 0) {
                status = JobStatus.PARTIAL_SUCCESS;
                message = String.format(
                        "Scanned %d overdue loans, upserted %d fines, locked %d cards (%d lock failures)",
                        scannedCount, affectedCount, lockedCardsInRun.size() - cardLockFailures, cardLockFailures);
            } else {
                message = String.format(
                        "Scanned %d overdue loans, upserted %d fines, locked %d cards",
                        scannedCount, affectedCount, lockedCardsInRun.size());
            }
        } catch (Exception ex) {
            status = JobStatus.FAILED;
            message = "Overdue scan failed: " + ex.getMessage();
            log.error("Overdue fine scan failed [triggerType={}]: {}", triggerType, ex.getMessage(), ex);
        } finally {
            running.set(false);
        }

        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        JobExecutionLog logEntry = JobExecutionLog.builder()
                .jobName(JOB_NAME)
                .triggerType(triggerType)
                .scannedCount(scannedCount)
                .affectedCount(affectedCount)
                .durationMs(durationMs)
                .status(status)
                .message(message)
                .executedAt(TimeConstants.now())
                .build();

        JobExecutionLog savedLog = jobExecutionLogRepository.save(logEntry);
        return JobExecutionLogResponse.from(savedLog);
    }

    @Transactional(readOnly = true)
    public JobStatusResponse getJobStatus() {
        JobExecutionLogResponse lastExecution = jobExecutionLogRepository
                .findFirstByJobNameOrderByExecutedAtDesc(JOB_NAME)
                .map(JobExecutionLogResponse::from)
                .orElse(null);

        return new JobStatusResponse(
                JOB_NAME,
                fineProperties.getScanCron(),
                TimeConstants.VN_ZONE_ID,
                running.get(),
                lastExecution
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<JobExecutionLogResponse> getJobLogs(Pageable pageable) {
        Page<JobExecutionLogResponse> page = jobExecutionLogRepository
                .findByJobNameOrderByExecutedAtDesc(JOB_NAME, pageable)
                .map(JobExecutionLogResponse::from);
        return PagedResponse.from(page);
    }

    private void sendOverdueLockNoticeBestEffort(OverdueLoanDto loan, FineCalculator.CalculationResult calc) {
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("patronName", loan.patronName());
        variables.put("cardNumber", loan.cardNumber());
        variables.put("bookTitle", loan.bookTitle());
        variables.put("copyBarcode", loan.copyBarcode());
        variables.put("dueDate", loan.dueDate().toString());
        variables.put("daysLate", calc.daysLate());
        variables.put("fineAmount", calc.amount());

        NotificationSendRequest notification = new NotificationSendRequest(
                loan.patronId(),
                loan.patronEmail(),
                loan.patronName(),
                "OVERDUE_LOCK_NOTICE",
                "BOTH",
                "Thông báo quá hạn trả sách và tạm khóa thẻ mượn (" + loan.cardNumber() + ")",
                loan.loanId(),
                "OVERDUE_LOCK:LOAN_" + loan.loanId(),
                variables
        );
        integrationGateway.sendNotificationBestEffort(notification);
    }
}
