package com.pandora.fine.service;

import com.pandora.fine.dto.external.OverdueLoanDto;
import com.pandora.fine.entity.Fine;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.FineType;
import com.pandora.fine.repository.FineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * Isolated per-loan transactional writer for the nightly overdue scan.
 * Runs each loan upsert in its own REQUIRES_NEW transaction so an OptimisticLockException
 * or UNIQUE(loan_id) conflict on one loan never rolls back or aborts other overdue loans.
 */
@Service
@RequiredArgsConstructor
public class OverdueFineUpsertTxService {

    private final FineRepository fineRepository;

    /**
     * Upserts the overdue fine for a single active loan inside an isolated REQUIRES_NEW transaction.
     *
     * @return true if a fine was created or updated; false if skipped because the fine is already settled or frozen.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean upsertOverdueFine(
            OverdueLoanDto loan,
            FineCalculator.CalculationResult calc,
            OffsetDateTime now
    ) {
        Fine existing = fineRepository.findByLoanId(loan.loanId()).orElse(null);
        if (existing != null) {
            if (existing.getStatus() != FineStatus.UNPAID || existing.getReturnedDate() != null) {
                return false;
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
            fineRepository.saveAndFlush(existing);
            return true;
        }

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
        fineRepository.saveAndFlush(created);
        return true;
    }
}
