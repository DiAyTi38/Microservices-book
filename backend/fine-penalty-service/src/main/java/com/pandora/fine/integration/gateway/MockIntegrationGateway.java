package com.pandora.fine.integration.gateway;

import com.pandora.fine.common.TimeConstants;
import com.pandora.fine.dto.external.CardResponse;
import com.pandora.fine.dto.external.NotificationSendRequest;
import com.pandora.fine.dto.external.OverdueLoanDto;
import com.pandora.fine.exception.CardExpiredException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Standalone mock gateway enabled only when app.integration.mock-enabled=true.
 * Mirrors seed data from BACKEND_ALIGNMENT.md Section 9.2 so Dev 4 can test and demo
 * end-to-end flows independently while S1/S3/S5 are offline.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.integration.mock-enabled", havingValue = "true")
public class MockIntegrationGateway implements FineIntegrationGateway {

    private final Map<String, String> cardStatuses = new ConcurrentHashMap<>(Map.of(
            "PDR-2026-0001", "ACTIVE",
            "PDR-2026-0002", "ACTIVE",
            "PDR-2026-0003", "ACTIVE",
            "PDR-2026-0004", "LOCKED",
            "PDR-2026-0005", "EXPIRED"
    ));

    @Override
    public List<OverdueLoanDto> fetchOverdueLoans(int minDaysLate) {
        LocalDate today = TimeConstants.today();
        OverdueLoanDto seedOverdueLoan = new OverdueLoanDto(
                4L,
                5L,
                "PDR-2026-0004",
                "Reader 4",
                "reader4@pandora.lib",
                3L,
                "BC-0005",
                "Designing Data-Intensive Applications",
                today.minusDays(23),
                today.minusDays(9),
                9
        );
        if (seedOverdueLoan.daysLate() < minDaysLate) {
            return List.of();
        }
        log.info("[MOCK-GATEWAY] Returning 1 overdue loan (loanId=4, daysLate=9)");
        return List.of(seedOverdueLoan);
    }

    @Override
    public CardResponse lockCardForOverdue(String cardNumber) {
        String current = cardStatuses.getOrDefault(cardNumber, "ACTIVE");
        if (!"EXPIRED".equals(current)) {
            cardStatuses.put(cardNumber, "LOCKED");
        }
        log.info("[MOCK-GATEWAY] Locked card {} (status={})", cardNumber, cardStatuses.get(cardNumber));
        return new CardResponse(null, cardNumber, null, cardStatuses.get(cardNumber),
                TimeConstants.today().minusYears(1), TimeConstants.today().plusYears(1), "OVERDUE_FINE");
    }

    @Override
    public CardResponse lockCardForLostBook(String cardNumber) {
        String current = cardStatuses.getOrDefault(cardNumber, "ACTIVE");
        if (!"EXPIRED".equals(current)) {
            cardStatuses.put(cardNumber, "LOCKED");
        }
        log.info("[MOCK-GATEWAY] Locked card {} for lost book (status={})", cardNumber, cardStatuses.get(cardNumber));
        return new CardResponse(null, cardNumber, null, cardStatuses.get(cardNumber),
                TimeConstants.today().minusYears(1), TimeConstants.today().plusYears(1), "LOST_BOOK_FINE");
    }

    @Override
    public CardResponse unlockCard(String cardNumber) {
        if ("EXPIRED".equals(cardStatuses.get(cardNumber))) {
            throw new CardExpiredException("Mock card " + cardNumber + " is EXPIRED and cannot be activated");
        }
        cardStatuses.put(cardNumber, "ACTIVE");
        log.info("[MOCK-GATEWAY] Activated card {}", cardNumber);
        return new CardResponse(null, cardNumber, null, "ACTIVE",
                TimeConstants.today().minusYears(1), TimeConstants.today().plusYears(1), null);
    }

    @Override
    public void sendNotificationBestEffort(NotificationSendRequest request) {
        log.info("[MOCK-GATEWAY] Notification dispatched [type={}, channel={}, dedupKey={}, patronId={}]",
                request.type(), request.channel(), request.dedupKey(), request.patronId());
    }
}
