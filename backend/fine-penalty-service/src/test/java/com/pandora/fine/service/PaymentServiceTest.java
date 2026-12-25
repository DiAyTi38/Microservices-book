package com.pandora.fine.service;

import com.pandora.fine.dto.external.CardResponse;
import com.pandora.fine.dto.request.PayBatchFinesRequest;
import com.pandora.fine.dto.request.PayFineRequest;
import com.pandora.fine.dto.response.PayBatchFinesResponse;
import com.pandora.fine.dto.response.PayFineResponse;
import com.pandora.fine.entity.Fine;
import com.pandora.fine.entity.PaymentTransaction;
import com.pandora.fine.entity.PaymentTransactionItem;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.PaymentMethod;
import com.pandora.fine.exception.ApiException;
import com.pandora.fine.exception.CardExpiredException;
import com.pandora.fine.exception.CardNotFoundException;
import com.pandora.fine.exception.DownstreamServiceException;
import com.pandora.fine.integration.gateway.FineIntegrationGateway;
import com.pandora.fine.repository.FineRepository;
import com.pandora.fine.repository.PaymentTransactionItemRepository;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private FineRepository fineRepository;
    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;
    @Mock
    private PaymentTransactionItemRepository paymentTransactionItemRepository;
    @Mock
    private FineIntegrationGateway integrationGateway;

    private PaymentService paymentService;
    private Authentication librarianAuth;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(
                fineRepository,
                paymentTransactionRepository,
                paymentTransactionItemRepository,
                integrationGateway
        );
        UserPrincipal librarian = new UserPrincipal(1L, "librarian", RoleName.LIBRARIAN, null);
        librarianAuth = new UsernamePasswordAuthenticationToken(
                librarian, null, List.of(new SimpleGrantedAuthority("ROLE_LIBRARIAN")));
    }

    private Fine sampleUnpaidFine() {
        return Fine.builder()
                .id(1L)
                .loanId(4L)
                .patronId(5L)
                .cardNumber("PDR-2026-0004")
                .patronName("Pham Duc Huy")
                .patronEmail("reader4@pandora.local")
                .bookTitle("Designing Data-Intensive Applications")
                .copyBarcode("BC-0005")
                .dueDate(LocalDate.now().minusDays(9))
                .returnedDate(LocalDate.now())
                .daysLate(9)
                .dailyRate(5000L)
                .amount(45_000L)
                .status(FineStatus.UNPAID)
                .build();
    }

    @Test
    void payFineShouldUnlockCardAndNotifyWhenNoUnpaidFinesRemain() {
        Fine fine = sampleUnpaidFine();
        when(fineRepository.findById(1L)).thenReturn(Optional.of(fine));
        when(paymentTransactionRepository.findByReferenceCode("CASH-REF-001")).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction tx = inv.getArgument(0);
            tx.setId(10L);
            return tx;
        });
        when(fineRepository.countByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(0L);

        PayFineResponse response = paymentService.payFine(
                1L, new PayFineRequest(PaymentMethod.CASH, "CASH-REF-001"), librarianAuth);

        assertThat(response.fineStatus()).isEqualTo(FineStatus.PAID);
        assertThat(response.amountPaid()).isEqualTo(45_000L);
        assertThat(response.cashierUsername()).isEqualTo("librarian");
        assertThat(response.remainingUnpaidCount()).isZero();
        assertThat(response.cardUnlocked()).isTrue();
        assertThat(response.unlockNote()).isNull();
        verify(integrationGateway).unlockCard("PDR-2026-0004");
        verify(integrationGateway).sendNotificationBestEffort(any());
    }

    @Test
    void payFineShouldNotUnlockCardWhenOtherUnpaidFinesRemain() {
        Fine fine = sampleUnpaidFine();
        when(fineRepository.findById(1L)).thenReturn(Optional.of(fine));
        when(paymentTransactionRepository.findByReferenceCode(any())).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction tx = inv.getArgument(0);
            tx.setId(11L);
            return tx;
        });
        when(fineRepository.countByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(1L);

        PayFineResponse response = paymentService.payFine(
                1L, new PayFineRequest(PaymentMethod.VIETQR, null), librarianAuth);

        assertThat(response.fineStatus()).isEqualTo(FineStatus.PAID);
        assertThat(response.remainingUnpaidCount()).isEqualTo(1L);
        assertThat(response.cardUnlocked()).isFalse();
        assertThat(response.unlockNote()).isEqualTo("REMAINING_UNPAID_FINES");
        verify(integrationGateway, never()).unlockCard(any());
    }

    @Test
    void payFineShouldKeepPaidStatusAndReturnCardExpiredNoteOn422() {
        Fine fine = sampleUnpaidFine();
        fine.setCardNumber("PDR-2026-0005");
        when(fineRepository.findById(1L)).thenReturn(Optional.of(fine));
        when(paymentTransactionRepository.findByReferenceCode(any())).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction tx = inv.getArgument(0);
            tx.setId(12L);
            return tx;
        });
        when(fineRepository.countByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(0L);
        doThrow(new CardExpiredException("Card expired")).when(integrationGateway).unlockCard("PDR-2026-0005");

        PayFineResponse response = paymentService.payFine(
                1L, new PayFineRequest(PaymentMethod.CASH, null), librarianAuth);

        assertThat(response.fineStatus()).isEqualTo(FineStatus.PAID);
        assertThat(response.cardUnlocked()).isFalse();
        assertThat(response.unlockNote()).isEqualTo("CARD_EXPIRED");
        verify(paymentTransactionRepository).save(any(PaymentTransaction.class));
        verify(integrationGateway).sendNotificationBestEffort(any());
    }

    @Test
    void payFineShouldKeepPaidStatusWhenIdentityServiceIsUnavailable() {
        Fine fine = sampleUnpaidFine();
        when(fineRepository.findById(1L)).thenReturn(Optional.of(fine));
        when(paymentTransactionRepository.findByReferenceCode(any())).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction tx = inv.getArgument(0);
            tx.setId(13L);
            return tx;
        });
        when(fineRepository.countByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(0L);
        doThrow(new DownstreamServiceException("IDENTITY_SERVICE_UNAVAILABLE", "down"))
                .when(integrationGateway).unlockCard("PDR-2026-0004");

        PayFineResponse response = paymentService.payFine(
                1L, new PayFineRequest(PaymentMethod.CASH, null), librarianAuth);

        assertThat(response.fineStatus()).isEqualTo(FineStatus.PAID);
        assertThat(response.cardUnlocked()).isFalse();
        assertThat(response.unlockNote()).isEqualTo("IDENTITY_SERVICE_UNAVAILABLE");
    }

    @Test
    void payFineShouldRejectAlreadyPaidFineWithConflict() {
        Fine fine = sampleUnpaidFine();
        fine.setStatus(FineStatus.PAID);
        when(fineRepository.findById(1L)).thenReturn(Optional.of(fine));

        assertThatThrownBy(() -> paymentService.payFine(
                1L, new PayFineRequest(PaymentMethod.CASH, null), librarianAuth))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(apiEx.getErrorCode()).isEqualTo("FINE_ALREADY_SETTLED");
                });
    }

    @Test
    void payFineShouldRejectWhenBookHasNotBeenReturnedYet() {
        Fine unreturnedFine = sampleUnpaidFine();
        unreturnedFine.setReturnedDate(null);
        when(fineRepository.findById(1L)).thenReturn(Optional.of(unreturnedFine));

        assertThatThrownBy(() -> paymentService.payFine(
                1L, new PayFineRequest(PaymentMethod.CASH, null), librarianAuth))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(apiEx.getErrorCode()).isEqualTo("LOAN_NOT_RETURNED");
                });

        verify(paymentTransactionRepository, never()).save(any());
        verify(integrationGateway, never()).unlockCard(any());
    }

    @Test
    void payFineShouldRecordCardNotFoundNoteWhenCardMissingInS1() {
        Fine fine = sampleUnpaidFine();
        when(fineRepository.findById(1L)).thenReturn(Optional.of(fine));
        when(paymentTransactionRepository.findByReferenceCode(any())).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction tx = inv.getArgument(0);
            tx.setId(14L);
            return tx;
        });
        when(fineRepository.countByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(0L);
        doThrow(new CardNotFoundException("Missing card")).when(integrationGateway).unlockCard("PDR-2026-0004");

        PayFineResponse response = paymentService.payFine(
                1L, new PayFineRequest(PaymentMethod.CASH, null), librarianAuth);

        assertThat(response.fineStatus()).isEqualTo(FineStatus.PAID);
        assertThat(response.cardUnlocked()).isFalse();
        assertThat(response.unlockNote()).isEqualTo("CARD_NOT_FOUND");
    }

    @Test
    void payBatchFinesShouldCollectMultipleFinesUnderSingleVietQrReferenceAndUnlockCard() {
        Fine fine1 = sampleUnpaidFine();
        Fine fine2 = Fine.builder()
                .id(2L)
                .loanId(8L)
                .patronId(5L)
                .cardNumber("PDR-2026-0004")
                .patronName("Pham Duc Huy")
                .patronEmail("reader4@pandora.local")
                .bookTitle("Clean Architecture")
                .copyBarcode("BC-0011")
                .dueDate(LocalDate.now().minusDays(6))
                .returnedDate(LocalDate.now())
                .daysLate(6)
                .dailyRate(5000L)
                .amount(30_000L)
                .status(FineStatus.UNPAID)
                .build();

        when(fineRepository.findAllById(any())).thenReturn(List.of(fine1, fine2));
        when(paymentTransactionRepository.findByReferenceCode("FT2635812345")).thenReturn(Optional.empty());
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction tx = inv.getArgument(0);
            tx.setId(25L);
            return tx;
        });
        when(fineRepository.countByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(0L);

        PayBatchFinesResponse res = paymentService.payBatchFines(
                new PayBatchFinesRequest(List.of(1L, 2L), PaymentMethod.VIETQR, "FT2635812345"),
                librarianAuth
        );

        assertThat(res.transactionId()).isEqualTo(25L);
        assertThat(res.fineIds()).containsExactly(1L, 2L);
        assertThat(res.totalAmountPaid()).isEqualTo(75_000L);
        assertThat(res.paidCount()).isEqualTo(2);
        assertThat(res.referenceCode()).isEqualTo("FT2635812345");
        assertThat(res.cardUnlocked()).isTrue();
        assertThat(fine1.getStatus()).isEqualTo(FineStatus.PAID);
        assertThat(fine2.getStatus()).isEqualTo(FineStatus.PAID);
        verify(paymentTransactionRepository).save(any(PaymentTransaction.class));
        verify(paymentTransactionItemRepository).saveAll(any());
        verify(integrationGateway).unlockCard("PDR-2026-0004");
        verify(integrationGateway).sendNotificationBestEffort(any());
    }

    @Test
    void payBatchFinesShouldRejectAtomicallyWhenAnyFineIsUnreturned() {
        Fine fine1 = sampleUnpaidFine();
        Fine unreturnedFine2 = sampleUnpaidFine();
        unreturnedFine2.setId(2L);
        unreturnedFine2.setReturnedDate(null);

        when(fineRepository.findAllById(any())).thenReturn(List.of(fine1, unreturnedFine2));

        assertThatThrownBy(() -> paymentService.payBatchFines(
                new PayBatchFinesRequest(List.of(1L, 2L), PaymentMethod.VIETQR, "FT2635812345"),
                librarianAuth
        ))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("LOAN_NOT_RETURNED");

        assertThat(fine1.getStatus()).isEqualTo(FineStatus.UNPAID);
        verify(fineRepository, never()).saveAll(any());
        verify(paymentTransactionRepository, never()).save(any());
        verify(paymentTransactionItemRepository, never()).saveAll(any());
    }

    @Test
    void payBatchFinesShouldRejectMixedPatronFines() {
        Fine fine1 = sampleUnpaidFine();
        Fine otherPatronFine = sampleUnpaidFine();
        otherPatronFine.setId(2L);
        otherPatronFine.setPatronId(99L);

        when(fineRepository.findAllById(any())).thenReturn(List.of(fine1, otherPatronFine));

        assertThatThrownBy(() -> paymentService.payBatchFines(
                new PayBatchFinesRequest(List.of(1L, 2L), PaymentMethod.VIETQR, "FT-MIXED"),
                librarianAuth
        ))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(apiEx.getErrorCode()).isEqualTo("MIXED_PATRON_FINES");
                });

        verify(paymentTransactionRepository, never()).save(any());
    }

    @Test
    void payBatchFinesShouldRejectDuplicateReferenceCodeBeforeAnyMutation() {
        Fine fine1 = sampleUnpaidFine();
        when(fineRepository.findAllById(any())).thenReturn(List.of(fine1));
        when(paymentTransactionRepository.findByReferenceCode("FT-DUP"))
                .thenReturn(Optional.of(PaymentTransaction.builder().id(99L).referenceCode("FT-DUP").build()));

        assertThatThrownBy(() -> paymentService.payBatchFines(
                new PayBatchFinesRequest(List.of(1L), PaymentMethod.VIETQR, "FT-DUP"),
                librarianAuth
        ))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(apiEx.getErrorCode()).isEqualTo("DUPLICATE_PAYMENT_REFERENCE");
                });

        assertThat(fine1.getStatus()).isEqualTo(FineStatus.UNPAID);
        verify(fineRepository, never()).saveAll(any());
        verify(paymentTransactionRepository, never()).save(any());
    }

    @Test
    void payFineShouldReportManualLockRemainsWhenS1KeepsCardLocked_H2() {
        Fine fine = sampleUnpaidFine();
        when(fineRepository.findById(1L)).thenReturn(Optional.of(fine));
        when(paymentTransactionRepository.findByReferenceCode(any())).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction tx = inv.getArgument(0);
            tx.setId(30L);
            return tx;
        });
        when(fineRepository.countByPatronIdAndStatus(5L, FineStatus.UNPAID)).thenReturn(0L);
        when(integrationGateway.unlockCard("PDR-2026-0004")).thenReturn(new CardResponse(
                4L, "PDR-2026-0004", 5L, "LOCKED",
                LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(6), "MANUAL_LIBRARIAN_LOCK"
        ));

        PayFineResponse res = paymentService.payFine(
                1L, new PayFineRequest(PaymentMethod.CASH, null), librarianAuth);

        assertThat(res.fineStatus()).isEqualTo(FineStatus.PAID);
        assertThat(res.cardUnlocked()).isFalse();
        assertThat(res.unlockNote()).isEqualTo("MANUAL_LOCK_REMAINS");
    }

    @Test
    void payFineShouldNotCallExternalServicesWhenDbCommitFails_M5() {
        PaymentService serviceWithFailingCommit = new PaymentService(
                fineRepository,
                paymentTransactionRepository,
                paymentTransactionItemRepository,
                integrationGateway,
                new org.springframework.transaction.support.TransactionOperations() {
                    @Override
                    public <T> T execute(org.springframework.transaction.support.TransactionCallback<T> action) {
                        throw new RuntimeException("Simulated DB commit failure");
                    }
                }
        );

        assertThatThrownBy(() -> serviceWithFailingCommit.payFine(
                1L, new PayFineRequest(PaymentMethod.CASH, "CASH-FAIL"), librarianAuth))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Simulated DB commit failure");

        verify(integrationGateway, never()).unlockCard(any());
        verify(integrationGateway, never()).sendNotificationBestEffort(any());
    }
}
