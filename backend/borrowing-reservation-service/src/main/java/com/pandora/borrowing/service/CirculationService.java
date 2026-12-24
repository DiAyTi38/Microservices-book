package com.pandora.borrowing.service;

import com.pandora.borrowing.client.dto.CardValidationResponse;
import com.pandora.borrowing.client.dto.CopyDetailResponse;
import com.pandora.borrowing.client.dto.SettleLostRequest;
import com.pandora.borrowing.client.dto.SettleReturnRequest;
import com.pandora.borrowing.client.dto.SettleReturnResponse;
import com.pandora.borrowing.client.dto.UnpaidFineSummaryResponse;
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
import com.pandora.borrowing.repository.LoanRepository;
import com.pandora.borrowing.security.AuthenticatedPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class CirculationService {

    private final LoanRepository loanRepository;
    private final DownstreamGateway downstreamGateway;
    private final LoanStateCalculator loanStateCalculator;
    private final Clock clock;

    /**
     * Circulation Desk Check-out (1 physical copy per request).
     * Intentionally not wrapped in a single @Transactional to avoid holding DB connections
     * across remote HTTP calls and to guarantee immediate compensating rollback on save failure.
     */
    public LoanResponse checkout(CheckoutRequest request, AuthenticatedPrincipal staffPrincipal) {
        String cardNumber = request.cardNumber().trim();
        String copyBarcode = request.copyBarcode().trim();

        // 1. Validate patron card in real time via S1
        CardValidationResponse card = downstreamGateway.validateCard(cardNumber);
        if (!card.valid()) {
            String reason = card.lockReason() != null && !card.lockReason().isBlank()
                    ? " (" + card.lockReason() + ")"
                    : "";
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "CARD_NOT_ACTIVE",
                    "Member card " + cardNumber + " is not eligible for borrowing. Status: " + card.status() + reason
            );
        }

        // 2. Enforce max 5 active loans per patron
        long activeCount = loanRepository.countByPatronIdAndStatus(card.patronId(), LoanStatus.ACTIVE);
        if (activeCount >= BorrowingConstants.MAX_ACTIVE_LOANS) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "MAX_ACTIVE_LOANS_REACHED",
                    "Patron has reached the maximum limit of " + BorrowingConstants.MAX_ACTIVE_LOANS + " active loans"
            );
        }

        // 2b. Real-time local guard in S3: block checkout if patron has any active loan overdue >= 4 days (beyond 3-day grace)
        LocalDate overdueCutoff = LocalDate.now(clock).minusDays(BorrowingConstants.CARD_LOCK_THRESHOLD_DAYS);
        if (loanRepository.existsByPatronIdAndStatusAndDueDateLessThanEqual(
                card.patronId(), LoanStatus.ACTIVE, overdueCutoff)) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "OVERDUE_LOAN_EXISTS",
                    "Patron has an active loan overdue by at least "
                            + BorrowingConstants.CARD_LOCK_THRESHOLD_DAYS
                            + " days and cannot borrow additional books"
            );
        }

        // 3. Verify zero unpaid fines in S4 (fail-closed)
        UnpaidFineSummaryResponse fineSummary = downstreamGateway.getUnpaidFineSummary(card.patronId());
        if (fineSummary.totalUnpaidAmount() > 0 || fineSummary.unpaidCount() > 0) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "UNPAID_FINE_EXISTS",
                    "Patron has unpaid fines totaling " + fineSummary.totalUnpaidAmount() + " VND and cannot borrow"
            );
        }

        // 4. Inspect physical copy in S2
        CopyDetailResponse copy = downstreamGateway.getCopyByBarcode(copyBarcode);
        if (!BorrowingConstants.COPY_STATUS_AVAILABLE.equalsIgnoreCase(copy.status())) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "COPY_NOT_AVAILABLE",
                    "Book copy " + copyBarcode + " is currently " + copy.status() + " and cannot be borrowed"
            );
        }

        // 5. Prevent borrowing two copies of the same book title concurrently
        if (loanRepository.existsByPatronIdAndBookIdAndStatus(card.patronId(), copy.bookId(), LoanStatus.ACTIVE)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_BOOK_LOAN",
                    "Patron already has an active loan for book '" + copy.title() + "'"
            );
        }

        // 6. Local guard before touching S2
        if (loanRepository.existsByCopyBarcodeAndStatus(copyBarcode, LoanStatus.ACTIVE)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "COPY_ALREADY_BORROWED",
                    "Book copy " + copyBarcode + " already has an active loan record"
            );
        }

        // 7. Atomically transition copy status AVAILABLE -> BORROWED in S2 (race-condition safe)
        downstreamGateway.updateCopyStatus(
                copyBarcode,
                BorrowingConstants.COPY_STATUS_AVAILABLE,
                BorrowingConstants.COPY_STATUS_BORROWED
        );

        // 8. Persist loan record with snapshot data; compensate S2 if DB persistence fails
        LocalDate loanDate = LocalDate.now(clock);
        LocalDate dueDate = loanDate.plusDays(BorrowingConstants.LOAN_DURATION_DAYS);

        Loan loan = Loan.builder()
                .patronId(card.patronId())
                .cardNumber(card.cardNumber() != null ? card.cardNumber() : cardNumber)
                .patronName(card.fullName())
                .patronEmail(card.email())
                .bookId(copy.bookId())
                .copyBarcode(copyBarcode)
                .bookTitle(copy.title())
                .status(LoanStatus.ACTIVE)
                .loanDate(loanDate)
                .dueDate(dueDate)
                .renewalCount(0)
                .librarianUsername(staffPrincipal.username())
                .build();

        Loan saved;
        try {
            saved = loanRepository.saveAndFlush(loan);
        } catch (DataIntegrityViolationException ex) {
            log.error("Integrity violation persisting loan for copy {}; rolling back copy status in S2", copyBarcode, ex);
            compensateCopyStatus(copyBarcode, BorrowingConstants.COPY_STATUS_BORROWED, BorrowingConstants.COPY_STATUS_AVAILABLE);
            if (ex.getMessage() != null && ex.getMessage().contains("uq_loans_active_patron_book")) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "DUPLICATE_BOOK_LOAN",
                        "Patron already has an active loan for book '" + copy.title() + "'"
                );
            }
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "COPY_ALREADY_BORROWED",
                    "Concurrent loan conflict detected for copy " + copyBarcode
            );
        } catch (RuntimeException ex) {
            log.error("Failed persisting loan for copy {}; rolling back copy status in S2", copyBarcode, ex);
            compensateCopyStatus(copyBarcode, BorrowingConstants.COPY_STATUS_BORROWED, BorrowingConstants.COPY_STATUS_AVAILABLE);
            throw new BusinessException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "LOAN_CREATION_FAILED",
                    "Failed to create loan record; physical copy status has been rolled back"
            );
        }

        // 9. Best-effort notification to S5 (never rolls back checkout)
        downstreamGateway.sendCheckoutNotificationBestEffort(saved);

        return loanStateCalculator.toLoanResponse(saved, loanDate);
    }

    /**
     * Circulation Desk Check-in.
     * For overdue returns (daysLate >= 4), settles the fine synchronously with S4 (idempotent by loanId)
     * before returning the copy in S2 and closing the loan record.
     */
    public CheckinResponse checkin(CheckinRequest request) {
        String copyBarcode = request.copyBarcode().trim();

        Loan loan = loanRepository.findByCopyBarcodeAndStatus(copyBarcode, LoanStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "ACTIVE_LOAN_NOT_FOUND",
                        "No active loan found for copy barcode: " + copyBarcode
                ));

        OffsetDateTime returnedAt = OffsetDateTime.now(clock);
        LocalDate returnedDate = returnedAt.toLocalDate();
        long daysLate = loanStateCalculator.calculateDaysLate(loan.getDueDate(), returnedDate);
        LoanEffectiveState stateBeforeReturn = loanStateCalculator.determineActiveState(daysLate);

        // 1. Transition copy status BORROWED -> AVAILABLE in S2 first so S4 is never mutated if S2 fails
        downstreamGateway.updateCopyStatus(
                copyBarcode,
                BorrowingConstants.COPY_STATUS_BORROWED,
                BorrowingConstants.COPY_STATUS_AVAILABLE
        );

        // 2. Settle fine immediately in S4 if past 3-day grace period (daysLate >= 4); compensate S2 if S4 fails
        SettleReturnResponse fineSettlement = null;
        if (daysLate >= BorrowingConstants.CARD_LOCK_THRESHOLD_DAYS) {
            SettleReturnRequest settleRequest = new SettleReturnRequest(
                    loan.getId(),
                    loan.getPatronId(),
                    loan.getCardNumber(),
                    loan.getPatronName(),
                    loan.getPatronEmail(),
                    loan.getBookTitle(),
                    loan.getCopyBarcode(),
                    loan.getDueDate(),
                    returnedDate
            );
            try {
                fineSettlement = downstreamGateway.settleReturn(settleRequest);
            } catch (RuntimeException ex) {
                log.error("Failed settling overdue return for loan {} in S4; rolling back copy {} to BORROWED in S2",
                        loan.getId(), copyBarcode, ex);
                compensateCopyStatus(copyBarcode, BorrowingConstants.COPY_STATUS_AVAILABLE, BorrowingConstants.COPY_STATUS_BORROWED);
                throw ex;
            }
        }

        // 3. Close loan in DB; compensate S2 back to BORROWED if DB update fails
        loan.setStatus(LoanStatus.RETURNED);
        loan.setReturnedAt(returnedAt);

        Loan saved;
        try {
            saved = loanRepository.saveAndFlush(loan);
        } catch (RuntimeException ex) {
            log.error("Failed updating loan {} to RETURNED; rolling back copy {} status to BORROWED in S2",
                    loan.getId(), copyBarcode, ex);
            compensateCopyStatus(copyBarcode, BorrowingConstants.COPY_STATUS_AVAILABLE, BorrowingConstants.COPY_STATUS_BORROWED);
            throw new BusinessException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "CHECKIN_FAILED",
                    "Failed to finalize loan return; physical copy status has been rolled back"
            );
        }

        LoanResponse loanResponse = loanStateCalculator.toLoanResponse(saved, returnedDate);
        return new CheckinResponse(
                loanResponse,
                daysLate,
                stateBeforeReturn,
                fineSettlement != null,
                fineSettlement
        );
    }

    /**
     * Circulation Desk Report Lost Book.
     * Atomically transitions physical copy BORROWED -> LOST in S2, settles overdue + replacement fine in S4
     * (setting returnedDate = lostDate so cashier can pay/waive and unlock the patron card),
     * and closes the loan in S3 as LOST with returnedAt = now.
     */
    public ReportLostResponse reportLost(Long loanId, ReportLostRequest request) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "LOAN_NOT_FOUND",
                        "Loan not found with id: " + loanId
                ));

        if (loan.getStatus() == LoanStatus.LOST) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "LOAN_ALREADY_LOST",
                    "Loan " + loanId + " has already been reported as LOST"
            );
        }
        if (loan.getStatus() != LoanStatus.ACTIVE || loan.getReturnedAt() != null) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "LOAN_NOT_ACTIVE",
                    "Only active loans can be reported as lost (current status: " + loan.getStatus() + ")"
            );
        }

        OffsetDateTime closedAt = OffsetDateTime.now(clock);
        LocalDate lostDate = closedAt.toLocalDate();
        long daysLate = loanStateCalculator.calculateDaysLate(loan.getDueDate(), lostDate);
        LoanEffectiveState stateBeforeLost = loanStateCalculator.determineActiveState(daysLate);
        long overdueAmount = loanStateCalculator.calculateEstimatedFine(daysLate);
        long replacementFee = request != null
                ? request.resolvedReplacementFee()
                : BorrowingConstants.DEFAULT_LOST_BOOK_REPLACEMENT_FEE;

        String copyBarcode = loan.getCopyBarcode();

        // 1. Transition copy status BORROWED -> LOST in S2 first
        downstreamGateway.updateCopyStatus(
                copyBarcode,
                BorrowingConstants.COPY_STATUS_BORROWED,
                BorrowingConstants.COPY_STATUS_LOST
        );

        // 2. Settle overdue + replacement fine in S4 (freezes returnedDate = lostDate); compensate S2 if S4 fails
        SettleLostRequest settleRequest = new SettleLostRequest(
                loan.getId(),
                loan.getPatronId(),
                loan.getCardNumber(),
                loan.getPatronName(),
                loan.getPatronEmail(),
                loan.getBookTitle(),
                copyBarcode,
                loan.getDueDate(),
                lostDate,
                replacementFee
        );

        SettleReturnResponse fineSettlement;
        try {
            fineSettlement = downstreamGateway.settleLost(settleRequest);
        } catch (RuntimeException ex) {
            log.error("Failed settling lost-book fine for loan {} in S4; rolling back copy {} to BORROWED in S2",
                    loan.getId(), copyBarcode, ex);
            compensateCopyStatus(copyBarcode, BorrowingConstants.COPY_STATUS_LOST, BorrowingConstants.COPY_STATUS_BORROWED);
            throw ex;
        }

        // 3. Close loan in S3 as LOST with returnedAt = closedAt; compensate S2 back to BORROWED if DB fails
        loan.setStatus(LoanStatus.LOST);
        loan.setReturnedAt(closedAt);

        Loan saved;
        try {
            saved = loanRepository.saveAndFlush(loan);
        } catch (RuntimeException ex) {
            log.error("Failed updating loan {} to LOST; rolling back copy {} status to BORROWED in S2",
                    loan.getId(), copyBarcode, ex);
            compensateCopyStatus(copyBarcode, BorrowingConstants.COPY_STATUS_LOST, BorrowingConstants.COPY_STATUS_BORROWED);
            throw new BusinessException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "LOST_REPORT_FAILED",
                    "Failed to finalize lost-book report; physical copy status has been rolled back"
            );
        }

        long totalFineAmount = fineSettlement != null ? fineSettlement.amount() : (overdueAmount + replacementFee);
        boolean fineIncurred = fineSettlement != null && fineSettlement.fineId() != null && totalFineAmount > 0L;

        LoanResponse loanResponse = loanStateCalculator.toLoanResponse(saved, lostDate);
        return new ReportLostResponse(
                loanResponse,
                daysLate,
                stateBeforeLost,
                overdueAmount,
                replacementFee,
                totalFineAmount,
                fineIncurred,
                fineSettlement
        );
    }

    private void compensateCopyStatus(String copyBarcode, String expectedCurrentStatus, String targetStatus) {
        try {
            downstreamGateway.updateCopyStatus(copyBarcode, expectedCurrentStatus, targetStatus);
        } catch (Exception rollbackEx) {
            log.error("CRITICAL: Compensating rollback failed for copy {} ({} -> {}): {}",
                    copyBarcode, expectedCurrentStatus, targetStatus, rollbackEx.getMessage(), rollbackEx);
        }
    }
}
