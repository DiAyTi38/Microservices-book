package com.pandora.fine.service;

import com.pandora.fine.config.FineProperties;
import com.pandora.fine.dto.request.SettleLostRequest;
import com.pandora.fine.dto.request.SettleReturnRequest;
import com.pandora.fine.dto.request.WaiveFineRequest;
import com.pandora.fine.dto.response.BatchPatronSummaryResponse;
import com.pandora.fine.dto.response.SettleReturnResponse;
import com.pandora.fine.dto.response.UnpaidSummaryResponse;
import com.pandora.fine.entity.Fine;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.FineType;
import com.pandora.fine.exception.ApiException;
import com.pandora.fine.integration.gateway.FineIntegrationGateway;
import com.pandora.fine.repository.FineRepository;
import com.pandora.fine.repository.JobExecutionLogRepository;
import com.pandora.fine.repository.PaymentTransactionRepository;
import com.pandora.fine.security.RoleName;
import com.pandora.fine.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FineServiceTest {

    @Mock
    private FineRepository fineRepository;
    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;
    @Mock
    private JobExecutionLogRepository jobExecutionLogRepository;
    @Mock
    private FineIntegrationGateway integrationGateway;

    private FineService fineService;

    @BeforeEach
    void setUp() {
        FineCalculator calculator = new FineCalculator(new FineProperties());
        fineService = new FineService(
                fineRepository,
                paymentTransactionRepository,
                jobExecutionLogRepository,
                calculator,
                integrationGateway
        );
    }

    @Test
    void settleReturnWithinGracePeriodShouldReturnNoFineAndNotPersist() {
        LocalDate dueDate = LocalDate.of(2026, 12, 10);
        SettleReturnRequest req = new SettleReturnRequest(
                3L, 4L, "PDR-2026-0003", "Reader 3", "reader3@pandora.lib",
                "Design Patterns (GoF)", "BC-0007", dueDate, dueDate.plusDays(2)
        );
        when(fineRepository.findByLoanId(3L)).thenReturn(Optional.empty());

        SettleReturnResponse res = fineService.settleReturn(req);

        assertThat(res.fineId()).isNull();
        assertThat(res.daysLate()).isEqualTo(2);
        assertThat(res.amount()).isZero();
        assertThat(res.status()).isEqualTo("NO_FINE");
        verify(fineRepository, never()).save(any());
        verify(integrationGateway, never()).lockCardForOverdue(any());
    }

    @Test
    void settleReturnAtDayNineShouldCreateFrozenFineAndLockCard() {
        LocalDate dueDate = LocalDate.of(2026, 12, 1);
        LocalDate returnedDate = LocalDate.of(2026, 12, 10);
        SettleReturnRequest req = new SettleReturnRequest(
                4L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.lib",
                "Designing Data-Intensive Applications", "BC-0005", dueDate, returnedDate
        );
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> {
            Fine f = inv.getArgument(0);
            f.setId(1L);
            return f;
        });

        SettleReturnResponse res = fineService.settleReturn(req);

        assertThat(res.fineId()).isEqualTo(1L);
        assertThat(res.daysLate()).isEqualTo(9);
        assertThat(res.amount()).isEqualTo(45_000L);
        assertThat(res.status()).isEqualTo("UNPAID");
        verify(integrationGateway).lockCardForOverdue("PDR-2026-0004");
    }

    @Test
    void settleReturnShouldNotRevertAlreadyPaidFine() {
        LocalDate dueDate = LocalDate.of(2026, 12, 1);
        LocalDate returnedDate = LocalDate.of(2026, 12, 10);
        Fine paidFine = Fine.builder()
                .id(1L).loanId(4L).patronId(5L).cardNumber("PDR-2026-0004")
                .daysLate(9).dailyRate(5000L).amount(45_000L).status(FineStatus.PAID)
                .build();
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.of(paidFine));
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));

        SettleReturnRequest req = new SettleReturnRequest(
                4L, 5L, "PDR-2026-0004", "Reader 4", "reader4@pandora.lib",
                "Designing Data-Intensive Applications", "BC-0005", dueDate, returnedDate
        );

        SettleReturnResponse res = fineService.settleReturn(req);

        assertThat(res.status()).isEqualTo("PAID");
        assertThat(paidFine.getReturnedDate()).isEqualTo(returnedDate);
        verify(integrationGateway, never()).lockCardForOverdue(any());
    }

    @Test
    void readerShouldBeBlockedFromViewingAnotherPatronSummary() {
        UserPrincipal reader = new UserPrincipal(2L, "reader1", RoleName.READER, "PDR-2026-0001");
        Authentication auth = new UsernamePasswordAuthenticationToken(
                reader, null, List.of(new SimpleGrantedAuthority("ROLE_READER")));

        assertThatThrownBy(() -> fineService.getUnpaidSummary(5L, auth))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(apiEx.getErrorCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void readerShouldBeAllowedToViewOwnSummary() {
        UserPrincipal reader = new UserPrincipal(5L, "reader4", RoleName.READER, "PDR-2026-0004");
        Authentication auth = new UsernamePasswordAuthenticationToken(
                reader, null, List.of(new SimpleGrantedAuthority("ROLE_READER")));
        when(fineRepository.countByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(1L);
        when(fineRepository.sumAmountByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(45_000L);

        UnpaidSummaryResponse summary = fineService.getUnpaidSummary(5L, auth);

        assertThat(summary.patronId()).isEqualTo(5L);
        assertThat(summary.unpaidCount()).isEqualTo(1L);
        assertThat(summary.totalUnpaidAmount()).isEqualTo(45_000L);
    }

    @Test
    void batchPatronSummaryShouldDefaultZeroForPatronsWithoutUnpaidFines() {
        FineRepository.PatronFineTotalProjection row5 = new FineRepository.PatronFineTotalProjection() {
            @Override
            public Long getPatronId() {
                return 5L;
            }

            @Override
            public Long getTotalAmount() {
                return 45_000L;
            }
        };
        when(fineRepository.sumAmountByPatronIdsAndStatus(any(), any())).thenReturn(List.of(row5));

        BatchPatronSummaryResponse response = fineService.getBatchPatronSummaries(List.of(2L, 3L, 4L, 5L));

        assertThat(response.summaries())
                .containsEntry(2L, 0L)
                .containsEntry(3L, 0L)
                .containsEntry(4L, 0L)
                .containsEntry(5L, 45_000L);
    }

    @Test
    void waiveFineShouldRejectWhenBookHasNotBeenReturnedYet() {
        Fine unreturnedFine = Fine.builder()
                .id(1L).loanId(4L).patronId(5L).cardNumber("PDR-2026-0004")
                .copyBarcode("BC-0005").returnedDate(null)
                .daysLate(9).dailyRate(5000L).amount(45_000L).status(FineStatus.UNPAID)
                .build();
        when(fineRepository.findById(1L)).thenReturn(Optional.of(unreturnedFine));

        UserPrincipal librarian = new UserPrincipal(1L, "librarian", RoleName.LIBRARIAN, null);
        Authentication auth = new UsernamePasswordAuthenticationToken(
                librarian, null, List.of(new SimpleGrantedAuthority("ROLE_LIBRARIAN")));

        assertThatThrownBy(() -> fineService.waiveFine(1L, new WaiveFineRequest("Goodwill"), auth))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(apiEx.getErrorCode()).isEqualTo("LOAN_NOT_RETURNED");
                });
    }

    @Test
    void syncUnpaidPatronSnapshotShouldNormalizeAndDelegate() {
        when(fineRepository.updatePatronSnapshotByPatronIdAndStatus(
                5L, FineStatus.UNPAID, "Pham Duc Huy", "reader4@gmail.com"
        )).thenReturn(1);

        int updated = fineService.syncUnpaidPatronSnapshot(5L, " Pham Duc Huy ", " Reader4@Gmail.com ");

        assertThat(updated).isEqualTo(1);
    }

    @Test
    void settleLostShouldUpdateExistingOverdueFineWithReplacementFeeAndFreezeReturnedDate() {
        LocalDate dueDate = LocalDate.of(2026, 12, 1);
        LocalDate lostDate = LocalDate.of(2026, 12, 10);
        Fine existingOverdue = Fine.builder()
                .id(1L).loanId(4L).patronId(5L).cardNumber("PDR-2026-0004")
                .daysLate(8).dailyRate(5_000L).amount(40_000L)
                .status(FineStatus.UNPAID).fineType(FineType.OVERDUE).replacementFee(0L)
                .returnedDate(null)
                .build();
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.of(existingOverdue));
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));

        SettleLostRequest req = new SettleLostRequest(
                4L, 5L, "PDR-2026-0004", "Pham Duc Huy", "reader4@pandora.local",
                "Designing Data-Intensive Applications", "BC-0005", dueDate, lostDate, 150_000L
        );

        SettleReturnResponse res = fineService.settleLost(req);

        assertThat(res.fineId()).isEqualTo(1L);
        assertThat(res.daysLate()).isEqualTo(9);
        assertThat(res.amount()).isEqualTo(195_000L);
        assertThat(res.status()).isEqualTo("UNPAID");
        assertThat(existingOverdue.getReturnedDate()).isEqualTo(lostDate);
        assertThat(existingOverdue.getFineType()).isEqualTo(FineType.LOST_BOOK);
        assertThat(existingOverdue.getReplacementFee()).isEqualTo(150_000L);
        verify(integrationGateway).lockCardForLostBook("PDR-2026-0004");
    }

    @Test
    void settleLostOnTimeBookWithReplacementFeeShouldCreatePayableLostFine() {
        LocalDate dueDate = LocalDate.of(2026, 12, 20);
        LocalDate lostDate = LocalDate.of(2026, 12, 10);
        when(fineRepository.findByLoanId(1L)).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> {
            Fine f = inv.getArgument(0);
            f.setId(9L);
            return f;
        });

        SettleLostRequest req = new SettleLostRequest(
                1L, 2L, "PDR-2026-0001", "Nguyen Minh Anh", "reader1@pandora.local",
                "Effective Java (3rd Edition)", "BC-0001", dueDate, lostDate, 150_000L
        );

        SettleReturnResponse res = fineService.settleLost(req);

        assertThat(res.fineId()).isEqualTo(9L);
        assertThat(res.daysLate()).isZero();
        assertThat(res.amount()).isEqualTo(150_000L);
        assertThat(res.status()).isEqualTo("UNPAID");
        verify(integrationGateway).lockCardForLostBook("PDR-2026-0001");
    }

    @Test
    void getPolicyShouldExposeConfiguredFineProperties_M4() {
        var policy = fineService.getPolicy();
        assertThat(policy.gracePeriodDays()).isEqualTo(3);
        assertThat(policy.cardLockThresholdDays()).isEqualTo(4);
        assertThat(policy.dailyRate()).isEqualTo(5_000L);
        assertThat(policy.maxFineDays()).isEqualTo(90);
        assertThat(policy.maxFineCap()).isEqualTo(450_000L);
    }

    @Test
    void revertSettlementShouldReopenOverdueFineReturnedDate_M1() {
        Fine frozenOverdue = Fine.builder()
                .id(1L).loanId(4L).patronId(5L).cardNumber("PDR-2026-0004")
                .dueDate(LocalDate.now().minusDays(9)).returnedDate(LocalDate.now())
                .daysLate(9).dailyRate(5_000L).amount(45_000L)
                .fineType(FineType.OVERDUE).status(FineStatus.UNPAID)
                .build();
        when(fineRepository.findByLoanId(4L)).thenReturn(Optional.of(frozenOverdue));
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = fineService.revertSettlement(4L);

        assertThat(res.outcome()).isEqualTo("REVERTED_RETURNED_DATE");
        assertThat(frozenOverdue.getReturnedDate()).isNull();
        verify(integrationGateway, never()).unlockCard(any());
    }

    @Test
    void revertSettlementShouldDeleteNewLostFineForNonOverdueBookAndUnlockCard_M1() {
        Fine lostOnTime = Fine.builder()
                .id(9L).loanId(1L).patronId(2L).cardNumber("PDR-2026-0001")
                .dueDate(LocalDate.now().plusDays(5)).returnedDate(LocalDate.now())
                .daysLate(0).dailyRate(5_000L).replacementFee(150_000L).amount(150_000L)
                .fineType(FineType.LOST_BOOK).status(FineStatus.UNPAID)
                .build();
        when(fineRepository.findByLoanId(1L)).thenReturn(Optional.of(lostOnTime));
        when(fineRepository.countByPatronIdAndStatus(2L, FineStatus.UNPAID)).thenReturn(0L);

        var res = fineService.revertSettlement(1L);

        assertThat(res.outcome()).isEqualTo("DELETED_NEW_FINE");
        assertThat(res.cardUnlocked()).isTrue();
        verify(fineRepository).delete(lostOnTime);
        verify(integrationGateway).unlockCard("PDR-2026-0001");
    }

    @Test
    void waiveFineShouldNotUnlockCardWhenDbCommitFails_M5() {
        FineService serviceWithFailingCommit = new FineService(
                fineRepository,
                paymentTransactionRepository,
                jobExecutionLogRepository,
                new FineCalculator(new FineProperties()),
                integrationGateway,
                new org.springframework.transaction.support.TransactionOperations() {
                    @Override
                    public <T> T execute(org.springframework.transaction.support.TransactionCallback<T> action) {
                        throw new RuntimeException("Simulated waive commit failure");
                    }
                }
        );

        UserPrincipal librarian = new UserPrincipal(1L, "librarian", RoleName.LIBRARIAN, null);
        Authentication auth = new UsernamePasswordAuthenticationToken(
                librarian, null, List.of(new SimpleGrantedAuthority("ROLE_LIBRARIAN")));

        assertThatThrownBy(() -> serviceWithFailingCommit.waiveFine(1L, new WaiveFineRequest("Goodwill"), auth))
                .isInstanceOf(RuntimeException.class);

        verify(integrationGateway, never()).unlockCard(any());
    }
}
