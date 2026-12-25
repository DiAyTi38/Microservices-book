package com.pandora.borrowing.service;

import com.pandora.borrowing.client.dto.FinePolicyResponse;
import com.pandora.borrowing.config.TimeConfig;
import com.pandora.borrowing.domain.entity.Loan;
import com.pandora.borrowing.domain.enums.LoanEffectiveState;
import com.pandora.borrowing.domain.enums.LoanStatus;
import com.pandora.borrowing.dto.response.LoanFeedItemResponse;
import com.pandora.borrowing.dto.response.LoanResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Component
public class LoanStateCalculator {

    private final FinePolicyProvider finePolicyProvider;

    @Autowired
    public LoanStateCalculator(FinePolicyProvider finePolicyProvider) {
        this.finePolicyProvider = finePolicyProvider != null
                ? finePolicyProvider
                : FinePolicyProvider.defaultStatic();
    }

    public LoanStateCalculator() {
        this(FinePolicyProvider.defaultStatic());
    }

    public int getCardLockThresholdDays() {
        return finePolicyProvider.getPolicy().cardLockThresholdDays();
    }

    public long calculateDaysLate(LocalDate dueDate, LocalDate referenceDate) {
        long diff = ChronoUnit.DAYS.between(dueDate, referenceDate);
        return Math.max(0L, diff);
    }

    public LoanEffectiveState determineActiveState(long daysLate) {
        if (daysLate <= 0L) {
            return LoanEffectiveState.ON_TIME;
        }
        FinePolicyResponse policy = finePolicyProvider.getPolicy();
        if (daysLate <= policy.gracePeriodDays()) {
            return LoanEffectiveState.GRACE;
        }
        return LoanEffectiveState.OVERDUE;
    }

    public LoanEffectiveState determineEffectiveState(Loan loan, LocalDate today) {
        if (loan.getStatus() == LoanStatus.RETURNED) {
            return LoanEffectiveState.RETURNED;
        }
        if (loan.getStatus() == LoanStatus.LOST) {
            return LoanEffectiveState.LOST;
        }
        return determineActiveState(calculateDaysLate(loan.getDueDate(), today));
    }

    public long calculateEstimatedFine(long daysLate) {
        FinePolicyResponse policy = finePolicyProvider.getPolicy();
        if (daysLate <= policy.gracePeriodDays()) {
            return 0L;
        }
        long billableDays = Math.min(daysLate, policy.maxFineDays());
        long uncapped = billableDays * policy.dailyRate();
        return Math.min(uncapped, policy.maxFineCap());
    }

    public boolean isEligibleForRenewByLoanState(Loan loan, LocalDate today) {
        return loan.getStatus() == LoanStatus.ACTIVE
                && loan.getReturnedAt() == null
                && loan.getRenewalCount() < BorrowingConstants.MAX_RENEWALS
                && !today.isAfter(loan.getDueDate());
    }

    public LoanResponse toLoanResponse(Loan loan, LocalDate today) {
        LocalDate referenceDate = loan.getReturnedAt() != null
                ? loan.getReturnedAt().atZoneSameInstant(TimeConfig.VN_ZONE).toLocalDate()
                : today;
        long daysLate = calculateDaysLate(loan.getDueDate(), referenceDate);
        LoanEffectiveState effectiveState = determineEffectiveState(loan, today);
        long estimatedFine = calculateEstimatedFine(daysLate);
        boolean canRenew = isEligibleForRenewByLoanState(loan, today);

        return new LoanResponse(
                loan.getId(),
                loan.getPatronId(),
                loan.getCardNumber(),
                loan.getPatronName(),
                loan.getPatronEmail(),
                loan.getBookId(),
                loan.getCopyBarcode(),
                loan.getBookTitle(),
                loan.getStatus(),
                effectiveState,
                loan.getLoanDate(),
                loan.getDueDate(),
                loan.getReturnedAt(),
                loan.getRenewalCount(),
                BorrowingConstants.MAX_RENEWALS,
                daysLate,
                estimatedFine,
                canRenew,
                loan.getLibrarianUsername(),
                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }

    public LoanFeedItemResponse toFeedItem(Loan loan, LocalDate today) {
        long daysLate = calculateDaysLate(loan.getDueDate(), today);
        return new LoanFeedItemResponse(
                loan.getId(),
                loan.getPatronId(),
                loan.getCardNumber(),
                loan.getPatronName(),
                loan.getPatronEmail(),
                loan.getBookId(),
                loan.getCopyBarcode(),
                loan.getBookTitle(),
                loan.getLoanDate(),
                loan.getDueDate(),
                daysLate
        );
    }
}
