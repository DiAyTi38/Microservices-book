package com.pandora.fine.integration.gateway;

import com.pandora.fine.dto.external.CardResponse;
import com.pandora.fine.dto.external.NotificationSendRequest;
import com.pandora.fine.dto.external.OverdueLoanDto;

import java.util.List;

public interface FineIntegrationGateway {

    List<OverdueLoanDto> fetchOverdueLoans(int minDaysLate);

    CardResponse lockCardForOverdue(String cardNumber);

    default CardResponse lockCardForLostBook(String cardNumber) {
        return lockCardForOverdue(cardNumber);
    }

    CardResponse unlockCard(String cardNumber);

    void sendNotificationBestEffort(NotificationSendRequest request);
}
