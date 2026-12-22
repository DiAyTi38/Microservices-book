package com.pandora.fine.service;

import com.pandora.fine.config.FineProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class FineCalculatorTest {

    private FineCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new FineCalculator(new FineProperties());
    }

    @Test
    void shouldReturnZeroForOnTimeAndBeforeDueDate() {
        LocalDate dueDate = LocalDate.of(2026, 12, 10);

        FineCalculator.CalculationResult beforeDue = calculator.calculate(dueDate, LocalDate.of(2026, 12, 8));
        assertThat(beforeDue.daysLate()).isZero();
        assertThat(beforeDue.effectiveState()).isEqualTo("ON_TIME");
        assertThat(beforeDue.amount()).isZero();
        assertThat(beforeDue.cardLockRequired()).isFalse();

        FineCalculator.CalculationResult onDue = calculator.calculate(dueDate, dueDate);
        assertThat(onDue.daysLate()).isZero();
        assertThat(onDue.effectiveState()).isEqualTo("ON_TIME");
        assertThat(onDue.amount()).isZero();
        assertThat(onDue.cardLockRequired()).isFalse();
    }

    @Test
    void shouldApplyThreeDayGracePeriodWithZeroFineAndNoCardLock() {
        LocalDate dueDate = LocalDate.of(2026, 12, 10);

        for (int lateDays : new int[]{1, 2, 3}) {
            FineCalculator.CalculationResult result = calculator.calculate(dueDate, dueDate.plusDays(lateDays));
            assertThat(result.daysLate()).isEqualTo(lateDays);
            assertThat(result.effectiveState()).isEqualTo("GRACE");
            assertThat(result.billableDays()).isZero();
            assertThat(result.amount()).isZero();
            assertThat(result.cardLockRequired()).isFalse();
            assertThat(result.isFineable()).isFalse();
        }
    }

    @Test
    void shouldChargeAndRequireCardLockFromDayFourOnward() {
        LocalDate dueDate = LocalDate.of(2026, 12, 10);

        FineCalculator.CalculationResult day4 = calculator.calculate(dueDate, dueDate.plusDays(4));
        assertThat(day4.daysLate()).isEqualTo(4);
        assertThat(day4.effectiveState()).isEqualTo("OVERDUE");
        assertThat(day4.billableDays()).isEqualTo(4);
        assertThat(day4.amount()).isEqualTo(20_000L);
        assertThat(day4.cardLockRequired()).isTrue();

        FineCalculator.CalculationResult day9 = calculator.calculate(dueDate, dueDate.plusDays(9));
        assertThat(day9.daysLate()).isEqualTo(9);
        assertThat(day9.billableDays()).isEqualTo(9);
        assertThat(day9.amount()).isEqualTo(45_000L);
        assertThat(day9.cardLockRequired()).isTrue();
    }

    @Test
    void shouldCapFineAtNinetyDaysAnd450000Vnd() {
        LocalDate dueDate = LocalDate.of(2026, 6, 1);

        FineCalculator.CalculationResult day90 = calculator.calculate(dueDate, dueDate.plusDays(90));
        assertThat(day90.billableDays()).isEqualTo(90);
        assertThat(day90.amount()).isEqualTo(450_000L);

        FineCalculator.CalculationResult day150 = calculator.calculate(dueDate, dueDate.plusDays(150));
        assertThat(day150.daysLate()).isEqualTo(150);
        assertThat(day150.billableDays()).isEqualTo(90);
        assertThat(day150.amount()).isEqualTo(450_000L);
        assertThat(day150.cardLockRequired()).isTrue();
    }
}
