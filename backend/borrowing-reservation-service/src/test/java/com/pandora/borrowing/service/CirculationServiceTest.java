package com.pandora.borrowing.service;

import com.pandora.borrowing.client.CatalogClient;
import com.pandora.borrowing.client.FineClient;
import com.pandora.borrowing.client.IdentityClient;
import com.pandora.borrowing.client.NotificationClient;
import com.pandora.borrowing.client.dto.CardValidationResponse;
import com.pandora.borrowing.client.dto.CopyDetailResponse;
import com.pandora.borrowing.client.dto.RevertSettlementResponse;
import com.pandora.borrowing.client.dto.SendNotificationRequest;
import com.pandora.borrowing.client.dto.SettleLostRequest;
import com.pandora.borrowing.client.dto.SettleReturnRequest;
import com.pandora.borrowing.client.dto.SettleReturnResponse;
import com.pandora.borrowing.client.dto.UnpaidFineSummaryResponse;
import com.pandora.borrowing.client.dto.UpdateCopyStatusRequest;
import com.pandora.borrowing.config.TimeConfig;
import com.pandora.borrowing.domain.entity.Loan;
import com.pandora.borrowing.domain.enums.LoanEffectiveState;
import com.pandora.borrowing.domain.enums.LoanStatus;
import com.pandora.borrowing.dto.request.CheckinRequest;
import com.pandora.borrowing.dto.request.CheckoutRequest;
import com.pandora.borrowing.dto.request.ReportLostRequest;
import com.pandora.borrowing.dto.response.CheckinResponse;
import com.pandora.borrowing.dto.response.LoanResponse;
import com.pandora.borrowing.dto.response.ReportLostResponse;
import com.pandora.borrowing.exception.BusinessException;
import com.pandora.borrowing.exception.DownstreamServiceException;
import com.pandora.borrowing.repository.LoanRepository;
import com.pandora.borrowing.security.AuthenticatedPrincipal;
import com.pandora.borrowing.security.RoleName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CirculationServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-15T03:00:00Z"), // 2026-12-15T10:00:00+07:00
            TimeConfig.VN_ZONE
    );

    @Mock
    private LoanRepository loanRepository;
    @Mock
    private IdentityClient identityClient;
    @Mock
    private CatalogClient catalogClient;
    @Mock
    private FineClient fineClient;
    @Mock
    private NotificationClient notificationClient;
    @Mock
    private CompensationOutboxService compensationOutboxService;

    private CirculationService circulationService;
    private AuthenticatedPrincipal librarian;

    @BeforeEach
    void setUp() {
        DownstreamGateway gateway = new DownstreamGateway(identityClient, catalogClient, fineClient, notificationClient);
        circulationService = new CirculationService(
                loanRepository,
                gateway,
                new LoanStateCalculator(),
                FIXED_CLOCK,
                new CheckoutPersistenceService(loanRepository),
                compensationOutboxService
        );
        librarian = new AuthenticatedPrincipal(1L, "librarian", RoleName.LIBRARIAN, null);
    }

    @Test
    void checkoutHappyPathPersistsLoanAndSendsBestEffortNotification() {
        stubValidCheckoutPreconditions();
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(inv -> {
            Loan loan = inv.getArgument(0);
            loan.setId(99L);
            return loan;
        });

        LoanResponse response = circulationService.checkout(
                new CheckoutRequest("PDR-2026-0001", "BC-0009"),
                librarian
        );

        assertThat(response.id()).isEqualTo(99L);
        assertThat(response.loanDate()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(response.dueDate()).isEqualTo(LocalDate.of(2026, 12, 29));
        assertThat(response.status()).isEqualTo(LoanStatus.ACTIVE);
        assertThat(response.effectiveState()).isEqualTo(LoanEffectiveState.ON_TIME);

        verify(catalogClient).updateCopyStatus("BC-0009", new UpdateCopyStatusRequest("AVAILABLE", "BORROWED"));
        ArgumentCaptor<SendNotificationRequest> notifCaptor = ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(notificationClient).sendNotification(notifCaptor.capture());
        assertThat(notifCaptor.getValue().type()).isEqualTo("LOAN_CHECKOUT");
        assertThat(notifCaptor.getValue().dedupKey()).isEqualTo("LOAN_CHECKOUT:LOAN_99");
    }

    @Test
    void checkoutSucceedsEvenWhenNotificationServiceIsDown() {
        stubValidCheckoutPreconditions();
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(inv -> {
            Loan loan = inv.getArgument(0);
            loan.setId(100L);
            return loan;
        });
        doThrow(new RuntimeException("Notification service down"))
                .when(notificationClient).sendNotification(any());

        LoanResponse response = circulationService.checkout(
                new CheckoutRequest("PDR-2026-0001", "BC-0009"),
                librarian
        );

        assertThat(response.id()).isEqualTo(100L);
        verify(catalogClient, never()).updateCopyStatus("BC-0009", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE"));
    }

    @Test
    void checkoutCompensatesCatalogStatusWhenDbSaveFails() {
        stubValidCheckoutPreconditions();
        when(loanRepository.saveAndFlush(any(Loan.class))).thenThrow(new RuntimeException("DB connection dropped"));

        assertThatThrownBy(() -> circulationService.checkout(
                new CheckoutRequest("PDR-2026-0001", "BC-0009"),
                librarian
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("LOAN_CREATION_FAILED");

        verify(catalogClient).updateCopyStatus("BC-0009", new UpdateCopyStatusRequest("AVAILABLE", "BORROWED"));
        verify(catalogClient).updateCopyStatus("BC-0009", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE"));
        verify(notificationClient, never()).sendNotification(any());
    }

    @Test
    void checkoutRejectsLockedCard() {
        when(identityClient.validateCard("PDR-2026-0004")).thenReturn(new CardValidationResponse(
                false, "PDR-2026-0004", 5L, "Pham Duc Huy", "reader4@pandora.local",
                "LOCKED", LocalDate.of(2027, 12, 31), "OVERDUE_FINE"
        ));

        assertThatThrownBy(() -> circulationService.checkout(
                new CheckoutRequest("PDR-2026-0004", "BC-0009"),
                librarian
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(be.getErrorCode()).isEqualTo("CARD_NOT_ACTIVE");
                });
    }

    @Test
    void checkoutRejectsWhenMaxActiveLoansReached() {
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(activeCard());
        when(loanRepository.countByPatronIdAndStatus(2L, LoanStatus.ACTIVE)).thenReturn(5L);

        assertThatThrownBy(() -> circulationService.checkout(
                new CheckoutRequest("PDR-2026-0001", "BC-0009"),
                librarian
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("MAX_ACTIVE_LOANS_REACHED");
    }

    @Test
    void checkoutRejectsWhenUnpaidFinesExist() {
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(activeCard());
        when(loanRepository.countByPatronIdAndStatus(2L, LoanStatus.ACTIVE)).thenReturn(1L);
        when(fineClient.getUnpaidSummary(2L)).thenReturn(new UnpaidFineSummaryResponse(2L, 1, 20_000L));

        assertThatThrownBy(() -> circulationService.checkout(
                new CheckoutRequest("PDR-2026-0001", "BC-0009"),
                librarian
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("UNPAID_FINE_EXISTS");
    }

    @Test
    void checkoutPropagatesCopyStatusConflictFromCatalog() {
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(activeCard());
        when(loanRepository.countByPatronIdAndStatus(2L, LoanStatus.ACTIVE)).thenReturn(1L);
        when(fineClient.getUnpaidSummary(2L)).thenReturn(new UnpaidFineSummaryResponse(2L, 0, 0L));
        when(catalogClient.getCopyByBarcode("BC-0009")).thenReturn(availableCopy());
        when(loanRepository.existsByPatronIdAndBookIdAndStatus(2L, 5L, LoanStatus.ACTIVE)).thenReturn(false);
        when(loanRepository.existsByCopyBarcodeAndStatus("BC-0009", LoanStatus.ACTIVE)).thenReturn(false);
        when(catalogClient.updateCopyStatus(eq("BC-0009"), any()))
                .thenThrow(new DownstreamServiceException("CatalogClient", 409, "COPY_STATUS_CONFLICT", "Conflict"));

        assertThatThrownBy(() -> circulationService.checkout(
                new CheckoutRequest("PDR-2026-0001", "BC-0009"),
                librarian
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(be.getErrorCode()).isEqualTo("COPY_STATUS_CONFLICT");
                });
        verify(loanRepository, never()).saveAndFlush(any());
    }

    @Test
    void checkinWithinGracePeriodDelegatesToFineServiceAndHandlesNoFine_M4() {
        Loan graceLoan = sampleActiveLoan(3L, "BC-0007", LocalDate.of(2026, 12, 12)); // 3 days late -> GRACE
        when(loanRepository.findByCopyBarcodeAndStatus("BC-0007", LoanStatus.ACTIVE)).thenReturn(Optional.of(graceLoan));
        when(fineClient.settleReturn(any(SettleReturnRequest.class)))
                .thenReturn(new SettleReturnResponse(null, 3L, 3L, 0L, "NO_FINE"));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        CheckinResponse response = circulationService.checkin(new CheckinRequest("BC-0007"));

        assertThat(response.daysLate()).isEqualTo(3L);
        assertThat(response.effectiveStateBeforeReturn()).isEqualTo(LoanEffectiveState.GRACE);
        assertThat(response.fineIncurred()).isFalse();
        assertThat(response.fineSettlement()).isNull();
        assertThat(response.loan().status()).isEqualTo(LoanStatus.RETURNED);

        verify(fineClient).settleReturn(any(SettleReturnRequest.class));
        verify(catalogClient).updateCopyStatus("BC-0007", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE"));
    }

    @Test
    void checkinOnTimeDoesNotCallFineService() {
        Loan onTimeLoan = sampleActiveLoan(1L, "BC-0001", LocalDate.of(2026, 12, 24));
        when(loanRepository.findByCopyBarcodeAndStatus("BC-0001", LoanStatus.ACTIVE)).thenReturn(Optional.of(onTimeLoan));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        CheckinResponse response = circulationService.checkin(new CheckinRequest("BC-0001"));

        assertThat(response.daysLate()).isZero();
        assertThat(response.fineIncurred()).isFalse();
        verify(fineClient, never()).settleReturn(any());
    }

    @Test
    void checkinOverdueSettlesFineInS4AndReturnsBook() {
        Loan overdueLoan = sampleActiveLoan(4L, "BC-0005", LocalDate.of(2026, 12, 6)); // 9 days late -> OVERDUE
        when(loanRepository.findByCopyBarcodeAndStatus("BC-0005", LoanStatus.ACTIVE)).thenReturn(Optional.of(overdueLoan));
        when(fineClient.settleReturn(any(SettleReturnRequest.class)))
                .thenReturn(new SettleReturnResponse(1L, 4L, 9L, 45_000L, "UNPAID"));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        CheckinResponse response = circulationService.checkin(new CheckinRequest("BC-0005"));

        assertThat(response.daysLate()).isEqualTo(9L);
        assertThat(response.effectiveStateBeforeReturn()).isEqualTo(LoanEffectiveState.OVERDUE);
        assertThat(response.fineIncurred()).isTrue();
        assertThat(response.fineSettlement().amount()).isEqualTo(45_000L);
        verify(catalogClient).updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE"));
    }

    @Test
    void checkinCompensatesCatalogStatusWhenDbUpdateFails() {
        Loan onTimeLoan = sampleActiveLoan(1L, "BC-0001", LocalDate.of(2026, 12, 24));
        when(loanRepository.findByCopyBarcodeAndStatus("BC-0001", LoanStatus.ACTIVE)).thenReturn(Optional.of(onTimeLoan));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenThrow(new RuntimeException("DB timeout"));

        assertThatThrownBy(() -> circulationService.checkin(new CheckinRequest("BC-0001")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("CHECKIN_FAILED");

        verify(catalogClient).updateCopyStatus("BC-0001", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE"));
        verify(catalogClient).updateCopyStatus("BC-0001", new UpdateCopyStatusRequest("AVAILABLE", "BORROWED"));
    }

    @Test
    void checkinFailsClosedAndCompensatesCatalogWhenFineServiceUnavailableForOverdueBook() {
        Loan overdueLoan = sampleActiveLoan(4L, "BC-0005", LocalDate.of(2026, 12, 6));
        when(loanRepository.findByCopyBarcodeAndStatus("BC-0005", LoanStatus.ACTIVE)).thenReturn(Optional.of(overdueLoan));
        when(fineClient.settleReturn(any())).thenThrow(
                new DownstreamServiceException("FineClient", 500, "INTERNAL_ERROR", "S4 crashed"));

        assertThatThrownBy(() -> circulationService.checkin(new CheckinRequest("BC-0005")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(be.getErrorCode()).isEqualTo("FINE_SERVICE_UNAVAILABLE");
                });

        verify(catalogClient).updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE"));
        verify(catalogClient).updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("AVAILABLE", "BORROWED"));
        verify(loanRepository, never()).saveAndFlush(any());
    }

    @Test
    void checkinDoesNotMutateFineServiceWhenCatalogUpdateFails() {
        Loan overdueLoan = sampleActiveLoan(4L, "BC-0005", LocalDate.of(2026, 12, 6));
        when(loanRepository.findByCopyBarcodeAndStatus("BC-0005", LoanStatus.ACTIVE)).thenReturn(Optional.of(overdueLoan));
        when(catalogClient.updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE")))
                .thenThrow(new DownstreamServiceException("CatalogClient", 503, "DOWN", "Catalog unavailable"));

        assertThatThrownBy(() -> circulationService.checkin(new CheckinRequest("BC-0005")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("CATALOG_SERVICE_UNAVAILABLE");

        verify(fineClient, never()).settleReturn(any());
        verify(loanRepository, never()).saveAndFlush(any());
    }

    @Test
    void reportLostOverdueLoanMarksCopyLostSettlesFineAndClosesLoan() {
        Loan overdueLoan = sampleActiveLoan(4L, "BC-0005", LocalDate.of(2026, 12, 6)); // 9 days late -> 45,000
        when(loanRepository.findById(4L)).thenReturn(Optional.of(overdueLoan));
        when(fineClient.settleLost(any(SettleLostRequest.class)))
                .thenReturn(new SettleReturnResponse(1L, 4L, 9L, 195_000L, "UNPAID"));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        ReportLostResponse response = circulationService.reportLost(4L, new ReportLostRequest(150_000L));

        assertThat(response.loan().status()).isEqualTo(LoanStatus.LOST);
        assertThat(response.loan().effectiveState()).isEqualTo(LoanEffectiveState.LOST);
        assertThat(response.loan().returnedAt()).isNotNull();
        assertThat(response.daysLate()).isEqualTo(9L);
        assertThat(response.overdueFineAmount()).isEqualTo(45_000L);
        assertThat(response.replacementFee()).isEqualTo(150_000L);
        assertThat(response.totalFineAmount()).isEqualTo(195_000L);
        assertThat(response.fineIncurred()).isTrue();
        verify(catalogClient).updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("BORROWED", "LOST"));
    }

    @Test
    void reportLostCompensatesCatalogStatusWhenFineServiceFails() {
        Loan overdueLoan = sampleActiveLoan(4L, "BC-0005", LocalDate.of(2026, 12, 6));
        when(loanRepository.findById(4L)).thenReturn(Optional.of(overdueLoan));
        when(fineClient.settleLost(any(SettleLostRequest.class))).thenThrow(
                new DownstreamServiceException("FineClient", 500, "INTERNAL_ERROR", "S4 down"));

        assertThatThrownBy(() -> circulationService.reportLost(4L, new ReportLostRequest(150_000L)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("FINE_SERVICE_UNAVAILABLE");

        verify(catalogClient).updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("BORROWED", "LOST"));
        verify(catalogClient).updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("LOST", "BORROWED"));
        verify(loanRepository, never()).saveAndFlush(any());
    }

    @Test
    void reportLostRejectsAlreadyLostLoan() {
        Loan lostLoan = sampleActiveLoan(4L, "BC-0005", LocalDate.of(2026, 12, 6));
        lostLoan.setStatus(LoanStatus.LOST);
        when(loanRepository.findById(4L)).thenReturn(Optional.of(lostLoan));

        assertThatThrownBy(() -> circulationService.reportLost(4L, new ReportLostRequest(150_000L)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(be.getErrorCode()).isEqualTo("LOAN_ALREADY_LOST");
                });

        verify(catalogClient, never()).updateCopyStatus(any(), any());
        verify(fineClient, never()).settleLost(any());
    }

    @Test
    void checkoutRejectsWhenPatronHasOverdueLoanBeyondGracePeriodEvenIfCardStillActive() {
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(activeCard());
        when(loanRepository.countByPatronIdAndStatus(2L, LoanStatus.ACTIVE)).thenReturn(1L);
        LocalDate expectedCutoff = LocalDate.of(2026, 12, 11); // FIXED_CLOCK 2026-12-15 - 4 days
        when(loanRepository.existsByPatronIdAndStatusAndDueDateLessThanEqual(2L, LoanStatus.ACTIVE, expectedCutoff))
                .thenReturn(true);

        assertThatThrownBy(() -> circulationService.checkout(new CheckoutRequest("PDR-2026-0001", "BC-0009"), librarian))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(be.getErrorCode()).isEqualTo("OVERDUE_LOAN_EXISTS");
                });

        verify(fineClient, never()).getUnpaidSummary(any());
        verify(catalogClient, never()).updateCopyStatus(any(), any());
        verify(loanRepository, never()).saveAndFlush(any());
    }

    @Test
    void checkoutUnderPatronLockRejectsSixthConcurrentLoanAndCompensatesCatalog_M3() {
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(activeCard());
        // Pre-check sees 4 loans, but once serialized inside advisory lock another desk just committed the 5th loan
        when(loanRepository.countByPatronIdAndStatus(2L, LoanStatus.ACTIVE)).thenReturn(4L, 5L);
        when(fineClient.getUnpaidSummary(2L)).thenReturn(new UnpaidFineSummaryResponse(2L, 0, 0L));
        when(catalogClient.getCopyByBarcode("BC-0009")).thenReturn(availableCopy());
        when(loanRepository.existsByPatronIdAndBookIdAndStatus(2L, 5L, LoanStatus.ACTIVE)).thenReturn(false);
        when(loanRepository.existsByCopyBarcodeAndStatus("BC-0009", LoanStatus.ACTIVE)).thenReturn(false);
        when(catalogClient.updateCopyStatus("BC-0009", new UpdateCopyStatusRequest("AVAILABLE", "BORROWED")))
                .thenReturn(availableCopy());

        assertThatThrownBy(() -> circulationService.checkout(
                new CheckoutRequest("PDR-2026-0001", "BC-0009"), librarian))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("MAX_ACTIVE_LOANS_REACHED");

        verify(loanRepository).acquirePatronCheckoutLock(2L);
        verify(catalogClient).updateCopyStatus("BC-0009", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE"));
        verify(loanRepository, never()).saveAndFlush(any());
    }

    @Test
    void checkinCompensatesBothFineSettlementAndCatalogWhenDbUpdateFails_M1() {
        Loan overdueLoan = sampleActiveLoan(4L, "BC-0005", LocalDate.of(2026, 12, 6));
        when(loanRepository.findByCopyBarcodeAndStatus("BC-0005", LoanStatus.ACTIVE)).thenReturn(Optional.of(overdueLoan));
        when(fineClient.settleReturn(any(SettleReturnRequest.class)))
                .thenReturn(new SettleReturnResponse(1L, 4L, 9L, 45_000L, "UNPAID"));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenThrow(new RuntimeException("DB crashed after S4 settle"));
        when(fineClient.revertSettlement(4L))
                .thenReturn(new RevertSettlementResponse(4L, 1L, "REVERTED_RETURNED_DATE", false));

        assertThatThrownBy(() -> circulationService.checkin(new CheckinRequest("BC-0005")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("CHECKIN_FAILED");

        verify(fineClient).revertSettlement(4L);
        verify(catalogClient).updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("AVAILABLE", "BORROWED"));
    }

    @Test
    void failedCompensationsAreEnqueuedIntoCompensationOutbox_M2() {
        Loan overdueLoan = sampleActiveLoan(4L, "BC-0005", LocalDate.of(2026, 12, 6));
        when(loanRepository.findByCopyBarcodeAndStatus("BC-0005", LoanStatus.ACTIVE)).thenReturn(Optional.of(overdueLoan));
        when(fineClient.settleReturn(any(SettleReturnRequest.class)))
                .thenReturn(new SettleReturnResponse(1L, 4L, 9L, 45_000L, "UNPAID"));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenThrow(new RuntimeException("DB write failed"));
        when(fineClient.revertSettlement(4L)).thenThrow(new RuntimeException("S4 unreachable during revert"));
        when(catalogClient.updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("BORROWED", "AVAILABLE")))
                .thenReturn(availableCopy());
        when(catalogClient.updateCopyStatus("BC-0005", new UpdateCopyStatusRequest("AVAILABLE", "BORROWED")))
                .thenThrow(new RuntimeException("S2 unreachable during rollback"));

        assertThatThrownBy(() -> circulationService.checkin(new CheckinRequest("BC-0005")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("CHECKIN_FAILED");

        verify(compensationOutboxService).enqueueFineRevert(eq(4L), any());
        verify(compensationOutboxService).enqueueCopyRollback(eq("BC-0005"), eq("AVAILABLE"), eq("BORROWED"), any());
    }

    private void stubValidCheckoutPreconditions() {
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(activeCard());
        when(loanRepository.countByPatronIdAndStatus(2L, LoanStatus.ACTIVE)).thenReturn(1L);
        when(fineClient.getUnpaidSummary(2L)).thenReturn(new UnpaidFineSummaryResponse(2L, 0, 0L));
        when(catalogClient.getCopyByBarcode("BC-0009")).thenReturn(availableCopy());
        when(loanRepository.existsByPatronIdAndBookIdAndStatus(2L, 5L, LoanStatus.ACTIVE)).thenReturn(false);
        when(loanRepository.existsByCopyBarcodeAndStatus("BC-0009", LoanStatus.ACTIVE)).thenReturn(false);
        when(catalogClient.updateCopyStatus("BC-0009", new UpdateCopyStatusRequest("AVAILABLE", "BORROWED")))
                .thenReturn(availableCopy());
    }

    private CardValidationResponse activeCard() {
        return new CardValidationResponse(
                true, "PDR-2026-0001", 2L, "Nguyen Minh Anh", "reader1@pandora.local",
                "ACTIVE", LocalDate.of(2027, 12, 31), null
        );
    }

    private CopyDetailResponse availableCopy() {
        return new CopyDetailResponse(
                9L, "BC-0009", 5L, "9781617294945", "Microservices Patterns",
                "AVAILABLE", "Floor 2 / Tech / Shelf 03"
        );
    }

    private Loan sampleActiveLoan(Long id, String barcode, LocalDate dueDate) {
        return Loan.builder()
                .id(id)
                .patronId(5L)
                .cardNumber("PDR-2026-0004")
                .patronName("Pham Duc Huy")
                .patronEmail("reader4@pandora.local")
                .bookId(3L)
                .copyBarcode(barcode)
                .bookTitle("Designing Data-Intensive Applications")
                .status(LoanStatus.ACTIVE)
                .loanDate(dueDate.minusDays(14))
                .dueDate(dueDate)
                .renewalCount(0)
                .librarianUsername("librarian")
                .build();
    }
}
