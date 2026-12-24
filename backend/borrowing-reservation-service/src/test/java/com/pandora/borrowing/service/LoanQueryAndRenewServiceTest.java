package com.pandora.borrowing.service;

import com.pandora.borrowing.client.CatalogClient;
import com.pandora.borrowing.client.FineClient;
import com.pandora.borrowing.client.IdentityClient;
import com.pandora.borrowing.client.NotificationClient;
import com.pandora.borrowing.client.dto.CardValidationResponse;
import com.pandora.borrowing.client.dto.SendNotificationRequest;
import com.pandora.borrowing.client.dto.UnpaidFineSummaryResponse;
import com.pandora.borrowing.config.TimeConfig;
import com.pandora.borrowing.domain.entity.Loan;
import com.pandora.borrowing.domain.enums.LoanStatus;
import com.pandora.borrowing.dto.response.LoanFeedItemResponse;
import com.pandora.borrowing.dto.response.LoanResponse;
import com.pandora.borrowing.exception.BusinessException;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoanQueryAndRenewServiceTest {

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

    private LoanQueryAndRenewService service;
    private AuthenticatedPrincipal reader1;

    @BeforeEach
    void setUp() {
        DownstreamGateway gateway = new DownstreamGateway(identityClient, catalogClient, fineClient, notificationClient);
        service = new LoanQueryAndRenewService(loanRepository, gateway, new LoanStateCalculator(), FIXED_CLOCK);
        reader1 = new AuthenticatedPrincipal(2L, "reader1", RoleName.READER, "PDR-2026-0001");
    }

    @Test
    void renewHappyPathExtendsDueDateBy14DaysAndUsesDistinctDedupKey() {
        Loan loan = sampleLoan(1L, 2L, LocalDate.of(2026, 12, 24), 0);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(new CardValidationResponse(
                true, "PDR-2026-0001", 2L, "Nguyen Minh Anh", "reader1@pandora.local",
                "ACTIVE", LocalDate.of(2027, 12, 31), null
        ));
        when(fineClient.getUnpaidSummary(2L)).thenReturn(new UnpaidFineSummaryResponse(2L, 0, 0L));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse response = service.renewLoan(1L, reader1);

        assertThat(response.renewalCount()).isEqualTo(1);
        assertThat(response.dueDate()).isEqualTo(LocalDate.of(2027, 1, 7));

        ArgumentCaptor<SendNotificationRequest> notifCaptor = ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(notificationClient).sendNotification(notifCaptor.capture());
        assertThat(notifCaptor.getValue().type()).isEqualTo("LOAN_RENEWED");
        assertThat(notifCaptor.getValue().dedupKey()).isEqualTo("LOAN_RENEWED:LOAN_1:R1");
    }

    @Test
    void renewBlocksIdorWhenReaderTargetsAnotherPatronsLoan() {
        Loan otherPatronsLoan = sampleLoan(2L, 3L, LocalDate.of(2026, 12, 17), 0);
        when(loanRepository.findById(2L)).thenReturn(Optional.of(otherPatronsLoan));

        assertThatThrownBy(() -> service.renewLoan(2L, reader1))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(be.getErrorCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void renewRejectsThirdRenewalAttempt() {
        Loan maxedLoan = sampleLoan(1L, 2L, LocalDate.of(2026, 12, 24), 2);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(maxedLoan));

        assertThatThrownBy(() -> service.renewLoan(1L, reader1))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("MAX_RENEWALS_REACHED");
    }

    @Test
    void renewRejectsPastDueLoanEvenDuringGracePeriod() {
        Loan graceLoan = sampleLoan(1L, 2L, LocalDate.of(2026, 12, 14), 0); // 1 day late
        when(loanRepository.findById(1L)).thenReturn(Optional.of(graceLoan));

        assertThatThrownBy(() -> service.renewLoan(1L, reader1))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("OVERDUE_LOAN_CANNOT_RENEW");
    }

    @Test
    void renewRejectsWhenCardLockedInRealtimeDespiteValidJwt() {
        Loan loan = sampleLoan(1L, 2L, LocalDate.of(2026, 12, 24), 0);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(new CardValidationResponse(
                false, "PDR-2026-0001", 2L, "Nguyen Minh Anh", "reader1@pandora.local",
                "LOCKED", LocalDate.of(2027, 12, 31), "OVERDUE_FINE"
        ));

        assertThatThrownBy(() -> service.renewLoan(1L, reader1))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("CARD_NOT_ACTIVE");
    }

    @Test
    void getOverdueLoansUsesExactCutoffDate() {
        Loan overdue = sampleLoan(4L, 5L, LocalDate.of(2026, 12, 6), 0);
        LocalDate expectedCutoff = LocalDate.of(2026, 12, 11); // Dec 15 - 4 days
        when(loanRepository.findByStatusAndDueDateLessThanEqualOrderByDueDateAsc(LoanStatus.ACTIVE, expectedCutoff))
                .thenReturn(List.of(overdue));

        List<LoanFeedItemResponse> items = service.getOverdueLoans(4);
        assertThat(items).hasSize(1);
        assertThat(items.get(0).loanId()).isEqualTo(4L);
        assertThat(items.get(0).daysLate()).isEqualTo(9L);
    }

    @Test
    void getDueSoonLoansUsesExactTargetDate() {
        Loan dueSoon = sampleLoan(2L, 3L, LocalDate.of(2026, 12, 17), 0);
        LocalDate expectedTarget = LocalDate.of(2026, 12, 17); // Dec 15 + 2 days
        when(loanRepository.findByStatusAndDueDateOrderByIdAsc(LoanStatus.ACTIVE, expectedTarget))
                .thenReturn(List.of(dueSoon));

        List<LoanFeedItemResponse> items = service.getDueSoonLoans(2);
        assertThat(items).hasSize(1);
        assertThat(items.get(0).loanId()).isEqualTo(2L);
        assertThat(items.get(0).daysLate()).isZero();
    }

    @Test
    void renewRefreshesStalePatronEmailAndNameFromIdentityService() {
        Loan loan = sampleLoan(1L, 2L, LocalDate.of(2026, 12, 24), 0);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(identityClient.validateCard("PDR-2026-0001")).thenReturn(new CardValidationResponse(
                true, "PDR-2026-0001", 2L, "Nguyen Minh Anh New", "reader1@gmail.com",
                "ACTIVE", LocalDate.of(2027, 12, 31), null
        ));
        when(fineClient.getUnpaidSummary(2L)).thenReturn(new UnpaidFineSummaryResponse(2L, 0, 0L));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse response = service.renewLoan(1L, reader1);

        assertThat(response.patronEmail()).isEqualTo("reader1@gmail.com");
        assertThat(response.patronName()).isEqualTo("Nguyen Minh Anh New");

        ArgumentCaptor<SendNotificationRequest> notifCaptor = ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(notificationClient).sendNotification(notifCaptor.capture());
        assertThat(notifCaptor.getValue().recipientEmail()).isEqualTo("reader1@gmail.com");
        assertThat(notifCaptor.getValue().recipientName()).isEqualTo("Nguyen Minh Anh New");
    }

    @Test
    void syncActivePatronSnapshotNormalizesValues() {
        when(loanRepository.updatePatronSnapshotByPatronIdAndStatus(
                2L, LoanStatus.ACTIVE, "Nguyen Minh Anh", "reader1@gmail.com"
        )).thenReturn(2);

        int updated = service.syncActivePatronSnapshot(2L, "  Nguyen Minh Anh ", " Reader1@Gmail.com ");

        assertThat(updated).isEqualTo(2);
    }

    @Test
    void renewRejectsWhenPatronHasAnotherLoanOverdueBeyondGracePeriod() {
        Loan onTimeLoan = sampleLoan(1L, 2L, LocalDate.of(2026, 12, 24), 0);
        LocalDate expectedCutoff = LocalDate.of(2026, 12, 11); // FIXED_CLOCK 2026-12-15 - 4 days
        when(loanRepository.findById(1L)).thenReturn(Optional.of(onTimeLoan));
        when(loanRepository.existsByPatronIdAndStatusAndDueDateLessThanEqual(2L, LoanStatus.ACTIVE, expectedCutoff))
                .thenReturn(true);

        assertThatThrownBy(() -> service.renewLoan(1L, reader1))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(be.getErrorCode()).isEqualTo("OVERDUE_LOAN_EXISTS");
                });
    }

    private Loan sampleLoan(Long id, Long patronId, LocalDate dueDate, int renewalCount) {
        return Loan.builder()
                .id(id)
                .patronId(patronId)
                .cardNumber("PDR-2026-0001")
                .patronName("Nguyen Minh Anh")
                .patronEmail("reader1@pandora.local")
                .bookId(1L)
                .copyBarcode("BC-0001")
                .bookTitle("Effective Java (3rd Edition)")
                .status(LoanStatus.ACTIVE)
                .loanDate(dueDate.minusDays(14))
                .dueDate(dueDate)
                .renewalCount(renewalCount)
                .librarianUsername("librarian")
                .build();
    }
}
