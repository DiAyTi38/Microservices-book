package com.pandora.fine.service;

import com.pandora.fine.common.TimeConstants;
import com.pandora.fine.config.FineProperties;
import com.pandora.fine.dto.external.NotificationSendRequest;
import com.pandora.fine.dto.external.OverdueLoanDto;
import com.pandora.fine.dto.response.JobExecutionLogResponse;
import com.pandora.fine.entity.Fine;
import com.pandora.fine.entity.JobExecutionLog;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.JobStatus;
import com.pandora.fine.enums.JobTriggerType;
import com.pandora.fine.exception.DownstreamServiceException;
import com.pandora.fine.integration.gateway.FineIntegrationGateway;
import com.pandora.fine.repository.FineRepository;
import com.pandora.fine.repository.JobExecutionLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OverdueScanServiceTest {

    @Mock
    private FineRepository fineRepository;
    @Mock
    private JobExecutionLogRepository jobExecutionLogRepository;
    @Mock
    private FineIntegrationGateway integrationGateway;

    private OverdueScanService scanService;

    @BeforeEach
    void setUp() {
        FineProperties properties = new FineProperties();
        FineCalculator calculator = new FineCalculator(properties);
        OverdueFineUpsertTxService upsertTxService = new OverdueFineUpsertTxService(fineRepository);
        scanService = new OverdueScanService(
                upsertTxService, jobExecutionLogRepository, calculator, integrationGateway, properties);
    }

    @Test
    void runOverdueScanShouldUpsertFinesDeduplicateCardLocksAndSendOverdueNotice() {
        LocalDate today = TimeConstants.today();
        OverdueLoanDto loan4 = new OverdueLoanDto(
                4L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.lib",
                3L, "BC-0005", "Designing Data-Intensive Applications",
                today.minusDays(23), today.minusDays(9), 9
        );
        OverdueLoanDto loan5SamePatron = new OverdueLoanDto(
                5L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.lib",
                2L, "BC-0004", "Clean Code",
                today.minusDays(18), today.minusDays(4), 4
        );
        when(integrationGateway.fetchOverdueLoans(4)).thenReturn(List.of(loan4, loan5SamePatron));
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.empty());
        when(fineRepository.findByLoanId(5L)).thenReturn(Optional.empty());
        when(fineRepository.saveAndFlush(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobExecutionLogRepository.save(any(JobExecutionLog.class))).thenAnswer(inv -> {
            JobExecutionLog log = inv.getArgument(0);
            log.setId(1L);
            return log;
        });

        JobExecutionLogResponse result = scanService.runOverdueScan(JobTriggerType.MANUAL);

        assertThat(result.status()).isEqualTo(JobStatus.SUCCESS);
        assertThat(result.scannedCount()).isEqualTo(2);
        assertThat(result.affectedCount()).isEqualTo(2);
        verify(fineRepository, times(2)).saveAndFlush(any(Fine.class));
        verify(integrationGateway, times(1)).lockCardForOverdue("PDR-2026-0004");

        ArgumentCaptor<NotificationSendRequest> notifCaptor = ArgumentCaptor.forClass(NotificationSendRequest.class);
        verify(integrationGateway, times(2)).sendNotificationBestEffort(notifCaptor.capture());
        assertThat(notifCaptor.getAllValues())
                .extracting(NotificationSendRequest::dedupKey)
                .containsExactly("OVERDUE_LOCK:LOAN_4", "OVERDUE_LOCK:LOAN_5");
        assertThat(notifCaptor.getAllValues())
                .extracting(NotificationSendRequest::type)
                .containsOnly("OVERDUE_LOCK_NOTICE");
    }

    @Test
    void runOverdueScanShouldSkipPaidOrFrozenFinesAndUpdateExistingUnpaidIdempotently() {
        LocalDate today = TimeConstants.today();
        OverdueLoanDto loanPaid = new OverdueLoanDto(
                4L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.lib",
                3L, "BC-0005", "DDIA", today.minusDays(23), today.minusDays(9), 9
        );
        OverdueLoanDto loanUnpaid = new OverdueLoanDto(
                6L, 6L, "PDR-2026-0006", "Reader 6", "reader6@pandora.lib",
                1L, "BC-0002", "Effective Java", today.minusDays(24), today.minusDays(10), 10
        );
        Fine paidFine = Fine.builder().id(1L).loanId(4L).status(FineStatus.PAID).build();
        Fine existingUnpaid = Fine.builder()
                .id(2L).loanId(6L).patronId(6L).cardNumber("PDR-2026-0006")
                .daysLate(9).dailyRate(5000L).amount(45_000L).status(FineStatus.UNPAID)
                .build();

        when(integrationGateway.fetchOverdueLoans(4)).thenReturn(List.of(loanPaid, loanUnpaid));
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.of(paidFine));
        when(fineRepository.findByLoanId(6L)).thenReturn(Optional.of(existingUnpaid));
        when(fineRepository.saveAndFlush(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobExecutionLogRepository.save(any(JobExecutionLog.class))).thenAnswer(inv -> inv.getArgument(0));

        JobExecutionLogResponse result = scanService.runOverdueScan(JobTriggerType.SCHEDULED);

        assertThat(result.status()).isEqualTo(JobStatus.SUCCESS);
        assertThat(result.scannedCount()).isEqualTo(2);
        assertThat(result.affectedCount()).isEqualTo(1);
        assertThat(existingUnpaid.getDaysLate()).isEqualTo(10);
        assertThat(existingUnpaid.getAmount()).isEqualTo(50_000L);
        verify(integrationGateway, never()).lockCardForOverdue("PDR-2026-0004");
        verify(integrationGateway).lockCardForOverdue("PDR-2026-0006");
    }

    @Test
    void runOverdueScanShouldLogFailedWhenBorrowingServiceIsDown() {
        when(integrationGateway.fetchOverdueLoans(4))
                .thenThrow(new DownstreamServiceException("BORROWING_SERVICE_UNAVAILABLE", "timeout"));
        when(jobExecutionLogRepository.save(any(JobExecutionLog.class))).thenAnswer(inv -> inv.getArgument(0));

        JobExecutionLogResponse result = scanService.runOverdueScan(JobTriggerType.MANUAL);

        assertThat(result.status()).isEqualTo(JobStatus.FAILED);
        assertThat(result.message()).contains("timeout");
        verify(jobExecutionLogRepository).save(any(JobExecutionLog.class));
    }

    @Test
    void runOverdueScanShouldLogPartialSuccessWhenCardLockFails() {
        LocalDate today = TimeConstants.today();
        OverdueLoanDto loan4 = new OverdueLoanDto(
                4L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.lib",
                3L, "BC-0005", "DDIA", today.minusDays(23), today.minusDays(9), 9
        );
        when(integrationGateway.fetchOverdueLoans(4)).thenReturn(List.of(loan4));
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.empty());
        when(fineRepository.saveAndFlush(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new DownstreamServiceException("IDENTITY_SERVICE_UNAVAILABLE", "S1 down"))
                .when(integrationGateway).lockCardForOverdue("PDR-2026-0004");
        when(jobExecutionLogRepository.save(any(JobExecutionLog.class))).thenAnswer(inv -> inv.getArgument(0));

        JobExecutionLogResponse result = scanService.runOverdueScan(JobTriggerType.MANUAL);

        assertThat(result.status()).isEqualTo(JobStatus.PARTIAL_SUCCESS);
        assertThat(result.affectedCount()).isEqualTo(1);
    }

    @Test
    void runOverdueScanShouldContinueOnOptimisticLockConflictAndReportPartialSuccess() {
        LocalDate today = TimeConstants.today();
        OverdueLoanDto conflictedLoan = new OverdueLoanDto(
                4L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.local",
                3L, "BC-0005", "DDIA", today.minusDays(23), today.minusDays(9), 9
        );
        OverdueLoanDto healthyLoan = new OverdueLoanDto(
                6L, 6L, "PDR-2026-0006", "Reader 6", "reader6@pandora.local",
                1L, "BC-0002", "Effective Java", today.minusDays(20), today.minusDays(6), 6
        );
        Fine existingLoan4 = Fine.builder()
                .id(1L).loanId(4L).patronId(5L).cardNumber("PDR-2026-0004")
                .daysLate(8).dailyRate(5000L).amount(40_000L).status(FineStatus.UNPAID)
                .build();

        when(integrationGateway.fetchOverdueLoans(4)).thenReturn(List.of(conflictedLoan, healthyLoan));
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.of(existingLoan4));
        when(fineRepository.findByLoanId(6L)).thenReturn(Optional.empty());
        when(fineRepository.saveAndFlush(any(Fine.class))).thenAnswer(inv -> {
            Fine f = inv.getArgument(0);
            if (Long.valueOf(4L).equals(f.getLoanId())) {
                throw new ObjectOptimisticLockingFailureException(Fine.class, 1L);
            }
            return f;
        });
        when(jobExecutionLogRepository.save(any(JobExecutionLog.class))).thenAnswer(inv -> inv.getArgument(0));

        JobExecutionLogResponse result = scanService.runOverdueScan(JobTriggerType.SCHEDULED);

        assertThat(result.status()).isEqualTo(JobStatus.PARTIAL_SUCCESS);
        assertThat(result.scannedCount()).isEqualTo(2);
        assertThat(result.affectedCount()).isEqualTo(1);
        assertThat(result.message()).contains("1 loan failures");
        verify(integrationGateway, never()).lockCardForOverdue("PDR-2026-0004");
        verify(integrationGateway).lockCardForOverdue("PDR-2026-0006");
        verify(integrationGateway, times(1)).sendNotificationBestEffort(any());
    }

    @Test
    void runOverdueScanShouldContinueOnUniqueConstraintViolationAndReportPartialSuccess() {
        LocalDate today = TimeConstants.today();
        OverdueLoanDto raceInsertLoan = new OverdueLoanDto(
                4L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.local",
                3L, "BC-0005", "DDIA", today.minusDays(23), today.minusDays(9), 9
        );
        OverdueLoanDto healthyLoan = new OverdueLoanDto(
                7L, 7L, "PDR-2026-0007", "Reader 7", "reader7@pandora.local",
                2L, "BC-0008", "Clean Code", today.minusDays(19), today.minusDays(5), 5
        );

        when(integrationGateway.fetchOverdueLoans(4)).thenReturn(List.of(raceInsertLoan, healthyLoan));
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.empty());
        when(fineRepository.findByLoanId(7L)).thenReturn(Optional.empty());
        when(fineRepository.saveAndFlush(any(Fine.class))).thenAnswer(inv -> {
            Fine f = inv.getArgument(0);
            if (Long.valueOf(4L).equals(f.getLoanId())) {
                throw new DataIntegrityViolationException("duplicate key value violates unique constraint fines_loan_id_key");
            }
            return f;
        });
        when(jobExecutionLogRepository.save(any(JobExecutionLog.class))).thenAnswer(inv -> inv.getArgument(0));

        JobExecutionLogResponse result = scanService.runOverdueScan(JobTriggerType.MANUAL);

        assertThat(result.status()).isEqualTo(JobStatus.PARTIAL_SUCCESS);
        assertThat(result.scannedCount()).isEqualTo(2);
        assertThat(result.affectedCount()).isEqualTo(1);
        verify(integrationGateway).lockCardForOverdue("PDR-2026-0007");
    }

    @Test
    void runOverdueScanShouldReportFailedWhenEveryScannedLoanFails() {
        LocalDate today = TimeConstants.today();
        OverdueLoanDto loan4 = new OverdueLoanDto(
                4L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.local",
                3L, "BC-0005", "DDIA", today.minusDays(23), today.minusDays(9), 9
        );
        when(integrationGateway.fetchOverdueLoans(4)).thenReturn(List.of(loan4));
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.empty());
        when(fineRepository.saveAndFlush(any(Fine.class)))
                .thenThrow(new DataIntegrityViolationException("DB write error"));
        when(jobExecutionLogRepository.save(any(JobExecutionLog.class))).thenAnswer(inv -> inv.getArgument(0));

        JobExecutionLogResponse result = scanService.runOverdueScan(JobTriggerType.SCHEDULED);

        assertThat(result.status()).isEqualTo(JobStatus.FAILED);
        assertThat(result.affectedCount()).isZero();
        assertThat(result.message()).contains("1 loan failures");
    }
}
