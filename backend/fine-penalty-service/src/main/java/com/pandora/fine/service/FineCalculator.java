package com.pandora.fine.service;

import com.pandora.fine.config.FineProperties;
import com.pandora.fine.dto.response.FinePolicyResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Component
@RequiredArgsConstructor
public class FineCalculator {

    private final FineProperties properties;

    public FinePolicyResponse getPolicy() {
        return new FinePolicyResponse(
                properties.getGracePeriodDays(),
                properties.getCardLockThresholdDays(),
                properties.getDailyRate(),
                properties.getMaxFineDays(),
                properties.getMaxFineCap()
        );
    }

    public CalculationResult calculate(LocalDate dueDate, LocalDate referenceDate) {
        long rawDaysLate = ChronoUnit.DAYS.between(dueDate, referenceDate);
        int daysLate = (int) Math.max(0L, rawDaysLate);

        if (daysLate <= 0) {
            return new CalculationResult(0, "ON_TIME", 0, properties.getDailyRate(), 0L, false);
        }

        if (daysLate <= properties.getGracePeriodDays()) {
            return new CalculationResult(daysLate, "GRACE", 0, properties.getDailyRate(), 0L, false);
        }

        int billableDays = Math.min(daysLate, properties.getMaxFineDays());
        long uncappedAmount = (long) billableDays * properties.getDailyRate();
        long amount = Math.min(uncappedAmount, properties.getMaxFineCap());
        boolean cardLockRequired = daysLate >= properties.getCardLockThresholdDays();

        return new CalculationResult(daysLate, "OVERDUE", billableDays, properties.getDailyRate(), amount, cardLockRequired);
    }

    public record CalculationResult(
            int daysLate,
            String effectiveState,
            int billableDays,
            long dailyRate,
            long amount,
            boolean cardLockRequired
    ) {
        public boolean isFineable() {
            return amount > 0L;
        }
    }
}
