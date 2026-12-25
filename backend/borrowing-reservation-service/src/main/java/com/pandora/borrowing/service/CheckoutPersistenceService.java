package com.pandora.borrowing.service;

import com.pandora.borrowing.domain.entity.Loan;
import com.pandora.borrowing.domain.enums.LoanStatus;
import com.pandora.borrowing.exception.BusinessException;
import com.pandora.borrowing.repository.LoanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Short-lived transactional boundary that acquires a PostgreSQL transaction-scoped advisory lock
 * per patronId before re-checking the 5-book active loan quota and overdue guard and inserting the loan (M3).
 * Prevents concurrent checkouts at two desks from exceeding MAX_ACTIVE_LOANS without holding DB locks across HTTP calls.
 */
@Service
@RequiredArgsConstructor
public class CheckoutPersistenceService {

    private final LoanRepository loanRepository;

    @Transactional
    public Loan persistLoanUnderPatronLock(Loan loan, LocalDate overdueCutoff, int cardLockThresholdDays) {
        loanRepository.acquirePatronCheckoutLock(loan.getPatronId());

        long activeCount = loanRepository.countByPatronIdAndStatus(loan.getPatronId(), LoanStatus.ACTIVE);
        if (activeCount >= BorrowingConstants.MAX_ACTIVE_LOANS) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "MAX_ACTIVE_LOANS_REACHED",
                    "Patron has reached the maximum limit of " + BorrowingConstants.MAX_ACTIVE_LOANS + " active loans"
            );
        }

        if (loanRepository.existsByPatronIdAndStatusAndDueDateLessThanEqual(
                loan.getPatronId(), LoanStatus.ACTIVE, overdueCutoff)) {
            throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "OVERDUE_LOAN_EXISTS",
                    "Patron has an active loan overdue by at least "
                            + cardLockThresholdDays
                            + " days and cannot borrow additional books"
            );
        }

        return loanRepository.saveAndFlush(loan);
    }
}
