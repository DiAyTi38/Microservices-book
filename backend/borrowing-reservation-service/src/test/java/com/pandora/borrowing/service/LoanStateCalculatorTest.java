package com.pandora.borrowing.service;

import com.pandora.borrowing.client.dto.FinePolicyResponse;
import com.pandora.borrowing.domain.entity.Loan;
import com.pandora.borrowing.domain.enums.LoanEffectiveState;
import com.pandora.borrowing.domain.enums.LoanStatus;
import com.pandora.borrowing.dto.response.LoanResponse;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoanStateCalculatorTest {

    private final LoanStateCalculator calculator = new LoanStateCalculator();

    @Test
    void shouldClassifyEffectiveStatesAndFinesAtAllBoundaries() {
        assertThat(calculator.determineActiveState(0)).isEqualTo(LoanEffectiveState.ON_TIME);
        assertThat(calculator.determineActiveState(1)).isEqualTo(LoanEffectiveState.GRACE);
        assertThat(calculator.determineActiveState(3)).isEqualTo(LoanEffectiveState.GRACE);
        assertThat(calculator.determineActiveState(4)).isEqualTo(LoanEffectiveState.OVERDUE);

        assertThat(calculator.calculateEstimatedFine(0)).isZero();
        assertThat(calculator.calculateEstimatedFine(3)).isZero();
        assertThat(calculator.calculateEstimatedFine(4)).isEqualTo(20_000L);
        assertThat(calculator.calculateEstimatedFine(9)).isEqualTo(45_000L);
        assertThat(calculator.calculateEstimatedFine(90)).isEqualTo(450_000L);
        assertThat(calculator.calculateEstimatedFine(150)).isEqualTo(450_000L);
    }

    @Test
    void shouldConvertReturnedAtUsingVietnamTimezone() {
        // 2026-12-15T17:30:00Z is 2026-12-16T00:30:00+07:00 in Asia/Ho_Chi_Minh (4 days after Dec 12)
        Loan loan = Loan.builder()
                .id(10L)
                .patronId(5L)
                .cardNumber("PDR-2026-0004")
                .patronName("Pham Duc Huy")
                .patronEmail("reader4@pandora.local")
                .bookId(3L)
                .copyBarcode("BC-0005")
                .bookTitle("DDIA")
                .status(LoanStatus.RETURNED)
                .loanDate(LocalDate.of(2026, 11, 28))
                .dueDate(LocalDate.of(2026, 12, 12))
                .returnedAt(OffsetDateTime.of(2026, 12, 15, 17, 30, 0, 0, ZoneOffset.UTC))
                .renewalCount(0)
                .librarianUsername("librarian")
                .build();

        LoanResponse response = calculator.toLoanResponse(loan, LocalDate.of(2026, 12, 16));
        assertThat(response.effectiveState()).isEqualTo(LoanEffectiveState.RETURNED);
        assertThat(response.daysLate()).isEqualTo(4L);
        assertThat(response.estimatedFineAmount()).isEqualTo(20_000L);
        assertThat(response.canRenew()).isFalse();
    }

    @Test
    void shouldUseDynamicPolicyFromFineServiceWhenConfigured_M4() {
        FinePolicyProvider customPolicy = FinePolicyProvider.fixed(
                new FinePolicyResponse(2, 3, 10_000L, 30, 300_000L)
        );
        LoanStateCalculator customCalculator = new LoanStateCalculator(customPolicy);

        assertThat(customCalculator.getCardLockThresholdDays()).isEqualTo(3);
        assertThat(customCalculator.determineActiveState(2)).isEqualTo(LoanEffectiveState.GRACE);
        assertThat(customCalculator.determineActiveState(3)).isEqualTo(LoanEffectiveState.OVERDUE);
        assertThat(customCalculator.calculateEstimatedFine(2)).isZero();
        assertThat(customCalculator.calculateEstimatedFine(3)).isEqualTo(30_000L);
        assertThat(customCalculator.calculateEstimatedFine(40)).isEqualTo(300_000L);
    }
}
