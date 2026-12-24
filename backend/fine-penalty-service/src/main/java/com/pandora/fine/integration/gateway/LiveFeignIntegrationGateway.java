package com.pandora.fine.integration.gateway;

import com.pandora.fine.dto.external.CardResponse;
import com.pandora.fine.dto.external.CardStatusUpdateRequest;
import com.pandora.fine.dto.external.NotificationSendRequest;
import com.pandora.fine.dto.external.OverdueLoanDto;
import com.pandora.fine.exception.CardExpiredException;
import com.pandora.fine.exception.CardNotFoundException;
import com.pandora.fine.exception.DownstreamServiceException;
import com.pandora.fine.integration.client.BorrowingServiceClient;
import com.pandora.fine.integration.client.IdentityServiceClient;
import com.pandora.fine.integration.client.NotificationServiceClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.integration.mock-enabled", havingValue = "false", matchIfMissing = true)
public class LiveFeignIntegrationGateway implements FineIntegrationGateway {

    private final BorrowingServiceClient borrowingServiceClient;
    private final IdentityServiceClient identityServiceClient;
    private final NotificationServiceClient notificationServiceClient;

    @Override
    public List<OverdueLoanDto> fetchOverdueLoans(int minDaysLate) {
        try {
            List<OverdueLoanDto> loans = borrowingServiceClient.getOverdueLoans(minDaysLate);
            return loans != null ? loans : Collections.emptyList();
        } catch (Exception ex) {
            throw new DownstreamServiceException(
                    "BORROWING_SERVICE_UNAVAILABLE",
                    "Failed to fetch overdue loans from borrowing-reservation-service: " + ex.getMessage(),
                    ex
            );
        }
    }

    @Override
    public CardResponse lockCardForOverdue(String cardNumber) {
        try {
            return identityServiceClient.updateCardStatus(cardNumber, CardStatusUpdateRequest.lockForOverdue());
        } catch (CardExpiredException | CardNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DownstreamServiceException(
                    "IDENTITY_SERVICE_UNAVAILABLE",
                    "Failed to lock card " + cardNumber + " via identity-service: " + ex.getMessage(),
                    ex
            );
        }
    }

    @Override
    public CardResponse lockCardForLostBook(String cardNumber) {
        try {
            return identityServiceClient.updateCardStatus(cardNumber, CardStatusUpdateRequest.lockForLostBook());
        } catch (CardExpiredException | CardNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DownstreamServiceException(
                    "IDENTITY_SERVICE_UNAVAILABLE",
                    "Failed to lock card " + cardNumber + " for lost book via identity-service: " + ex.getMessage(),
                    ex
            );
        }
    }

    @Override
    public CardResponse unlockCard(String cardNumber) {
        try {
            return identityServiceClient.updateCardStatus(cardNumber, CardStatusUpdateRequest.activate());
        } catch (CardExpiredException | CardNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DownstreamServiceException(
                    "IDENTITY_SERVICE_UNAVAILABLE",
                    "Failed to activate card " + cardNumber + " via identity-service: " + ex.getMessage(),
                    ex
            );
        }
    }

    @Override
    public void sendNotificationBestEffort(NotificationSendRequest request) {
        try {
            notificationServiceClient.sendNotification(request);
        } catch (Exception ex) {
            log.warn("Best-effort notification failed [type={}, dedupKey={}, patronId={}]: {}",
                    request.type(), request.dedupKey(), request.patronId(), ex.getMessage());
        }
    }
}
