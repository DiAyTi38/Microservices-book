package com.pandora.borrowing.service;

import com.pandora.borrowing.client.dto.CardValidationResponse;
import com.pandora.borrowing.client.dto.UnpaidFineSummaryResponse;
import com.pandora.borrowing.domain.entity.Loan;
import com.pandora.borrowing.domain.enums.LoanEffectiveState;
import com.pandora.borrowing.domain.enums.LoanStatus;
import com.pandora.borrowing.dto.common.PagedResponse;
import com.pandora.borrowing.dto.response.LoanFeedItemResponse;
import com.pandora.borrowing.dto.response.LoanResponse;
import com.pandora.borrowing.dto.response.PatronLoanSummaryResponse;
import com.pandora.borrowing.exception.BusinessException;
import com.pandora.borrowing.repository.LoanRepository;
import com.pandora.borrowing.security.AuthenticatedPrincipal;
import jakarta.persistence.OptimisticLockException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LoanQueryAndRenewService {

    private final LoanRepository loanRepository;
    private final DownstreamGateway downstreamGateway;
    private final LoanStateCalculator loanStateCalculator;
    private final Clock clock;

    /**
     * Online Loan Renewal (+14 days) enforcing all 5 conditions from Spec v1.1 Section 4.2.
     */
    public LoanResponse renewLoan(Long loanId, AuthenticatedPrincipal principal) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "LOAN_NOT_FOUND",
                        "Loan not found with id: " + loanId
                ));

        // Condition 2 (IDOR protection): READER may only renew their own loans
        assertReaderOwnsPatronId(principal, loan.getPatronId());

        // Condition 1: Loan must be ACTIVE and not returned
        if (loan.getStatus() != LoanStatus.ACTIVE || loan.getReturnedAt() != null) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "LOAN_NOT_ACTIVE",
                    "Only active loans can be renewed"
            );
        }

        // Condition 3: Max 2 renewals
        if (loan.getRenewalCount() >= BorrowingConstants.MAX_RENEWALS) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "MAX_RENEWALS_REACHED",
                    "Loan has already reached the maximum of " + BorrowingConstants.MAX_RENEWALS + " renewals"
            );
        }

        // Condition 4: Must not be past due date (today <= dueDate)
        LocalDate today = LocalDate.now(clock);
        if (today.isAfter(loan.getDueDate())) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "OVERDUE_LOAN_CANNOT_RENEW",
                    "Cannot renew a loan that is already past its due date (" + loan.getDueDate() + ")"
            );
        }

        // Condition 4b: Block renewal if patron has any other active loan overdue >= S4's threshold (M4 / H4)
        int cardLockThresholdDays = loanStateCalculator.getCardLockThresholdDays();
        LocalDate overdueCutoff = today.minusDays(cardLockThresholdDays);
        if (loanRepository.existsByPatronIdAndStatusAndDueDateLessThanEqual(
                loan.getPatronId(), LoanStatus.ACTIVE, overdueCutoff)) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "OVERDUE_LOAN_EXISTS",
                    "Cannot renew while patron has an active loan overdue by at least "
                            + cardLockThresholdDays + " days"
            );
        }

        // Condition 5a: Real-time card validation via S1 (JWT alone is insufficient)
        CardValidationResponse card = downstreamGateway.validateCard(loan.getCardNumber());
        if (!card.valid()) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "CARD_NOT_ACTIVE",
                    "Member card " + loan.getCardNumber() + " is not ACTIVE (status: " + card.status() + ")"
            );
        }

        // Condition 5b: Zero unpaid fines via S4
        UnpaidFineSummaryResponse fineSummary = downstreamGateway.getUnpaidFineSummary(loan.getPatronId());
        if (fineSummary.totalUnpaidAmount() > 0 || fineSummary.unpaidCount() > 0) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "UNPAID_FINE_EXISTS",
                    "Cannot renew while patron has unpaid fines totaling " + fineSummary.totalUnpaidAmount() + " VND"
            );
        }

        // Refresh denormalized patron snapshot from live S1 validation so renewal & future notifications use latest email
        if (card.fullName() != null && !card.fullName().isBlank()) {
            loan.setPatronName(card.fullName().trim());
        }
        if (card.email() != null && !card.email().isBlank()) {
            loan.setPatronEmail(card.email().trim().toLowerCase());
        }

        loan.setDueDate(loan.getDueDate().plusDays(BorrowingConstants.RENEW_EXTENSION_DAYS));
        loan.setRenewalCount(loan.getRenewalCount() + 1);
        Loan saved;
        try {
            saved = loanRepository.saveAndFlush(loan);
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "CONCURRENT_LOAN_MODIFICATION",
                    "Loan was modified concurrently; please refresh and retry"
            );
        }

        // Best-effort notification to S5
        downstreamGateway.sendRenewalNotificationBestEffort(saved);

        return loanStateCalculator.toLoanResponse(saved, today);
    }

    @Transactional(readOnly = true)
    public PagedResponse<LoanResponse> getPatronLoans(
            Long patronId,
            LoanStatus status,
            Pageable pageable,
            AuthenticatedPrincipal principal
    ) {
        assertReaderOwnsPatronId(principal, patronId);
        LocalDate today = LocalDate.now(clock);

        Page<Loan> page = (status != null)
                ? loanRepository.findByPatronIdAndStatus(patronId, status, pageable)
                : loanRepository.findByPatronId(patronId, pageable);

        return PagedResponse.from(page.map(loan -> loanStateCalculator.toLoanResponse(loan, today)));
    }

    @Transactional(readOnly = true)
    public PatronLoanSummaryResponse getPatronLoanSummary(Long patronId, AuthenticatedPrincipal principal) {
        assertReaderOwnsPatronId(principal, patronId);
        LocalDate today = LocalDate.now(clock);

        List<Loan> activeLoans = loanRepository.findByPatronIdAndStatusOrderByDueDateAsc(patronId, LoanStatus.ACTIVE);
        LocalDate nearestDueDate = activeLoans.isEmpty() ? null : activeLoans.get(0).getDueDate();
        Long daysUntilNearestDue = nearestDueDate == null ? null : ChronoUnit.DAYS.between(today, nearestDueDate);

        int graceCount = 0;
        int overdueCount = 0;
        for (Loan loan : activeLoans) {
            LoanEffectiveState state = loanStateCalculator.determineEffectiveState(loan, today);
            if (state == LoanEffectiveState.GRACE) {
                graceCount++;
            } else if (state == LoanEffectiveState.OVERDUE) {
                overdueCount++;
            }
        }

        return new PatronLoanSummaryResponse(
                patronId,
                activeLoans.size(),
                BorrowingConstants.MAX_ACTIVE_LOANS,
                nearestDueDate,
                daysUntilNearestDue,
                graceCount,
                overdueCount
        );
    }

    @Transactional(readOnly = true)
    public LoanResponse getActiveLoanByCopyBarcode(String barcode) {
        LocalDate today = LocalDate.now(clock);
        Loan loan = loanRepository.findByCopyBarcodeAndStatus(barcode.trim(), LoanStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "ACTIVE_LOAN_NOT_FOUND",
                        "No active loan found for copy barcode: " + barcode
                ));
        return loanStateCalculator.toLoanResponse(loan, today);
    }

    @Transactional(readOnly = true)
    public PagedResponse<LoanResponse> searchLoans(String cardNumber, LoanStatus status, Pageable pageable) {
        LocalDate today = LocalDate.now(clock);
        String trimmedCard = (cardNumber != null && !cardNumber.isBlank()) ? cardNumber.trim() : null;

        Page<Loan> page;
        if (trimmedCard != null && status != null) {
            page = loanRepository.findByCardNumberAndStatus(trimmedCard, status, pageable);
        } else if (trimmedCard != null) {
            page = loanRepository.findByCardNumber(trimmedCard, pageable);
        } else if (status != null) {
            page = loanRepository.findByStatus(status, pageable);
        } else {
            page = loanRepository.findAll(pageable);
        }
        return PagedResponse.from(page.map(loan -> loanStateCalculator.toLoanResponse(loan, today)));
    }

    @Transactional(readOnly = true)
    public List<LoanFeedItemResponse> getOverdueLoans(int minDaysLate) {
        if (minDaysLate < 1) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PARAMETER",
                    "minDaysLate must be at least 1"
            );
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate cutoffDate = today.minusDays(minDaysLate);
        return loanRepository.findByStatusAndDueDateLessThanEqualOrderByDueDateAsc(LoanStatus.ACTIVE, cutoffDate)
                .stream()
                .map(loan -> loanStateCalculator.toFeedItem(loan, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LoanFeedItemResponse> getDueSoonLoans(int days) {
        if (days < 0) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PARAMETER",
                    "days must be 0 or greater"
            );
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate targetDueDate = today.plusDays(days);
        return loanRepository.findByStatusAndDueDateOrderByIdAsc(LoanStatus.ACTIVE, targetDueDate)
                .stream()
                .map(loan -> loanStateCalculator.toFeedItem(loan, today))
                .toList();
    }

    @Transactional
    public int syncActivePatronSnapshot(Long patronId, String patronName, String patronEmail) {
        return loanRepository.updatePatronSnapshotByPatronIdAndStatus(
                patronId,
                LoanStatus.ACTIVE,
                patronName.trim(),
                patronEmail.trim().toLowerCase()
        );
    }

    private void assertReaderOwnsPatronId(AuthenticatedPrincipal principal, Long targetPatronId) {
        if (principal != null && principal.isReader() && !principal.id().equals(targetPatronId)) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "Readers are only permitted to access or renew their own loans"
            );
        }
    }
}
