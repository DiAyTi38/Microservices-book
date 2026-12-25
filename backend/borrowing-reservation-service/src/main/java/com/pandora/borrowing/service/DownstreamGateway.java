package com.pandora.borrowing.service;

import com.pandora.borrowing.client.CatalogClient;
import com.pandora.borrowing.client.FineClient;
import com.pandora.borrowing.client.IdentityClient;
import com.pandora.borrowing.client.NotificationClient;
import com.pandora.borrowing.client.dto.CardValidationResponse;
import com.pandora.borrowing.client.dto.CopyDetailResponse;
import com.pandora.borrowing.client.dto.FinePolicyResponse;
import com.pandora.borrowing.client.dto.RevertSettlementResponse;
import com.pandora.borrowing.client.dto.SendNotificationRequest;
import com.pandora.borrowing.client.dto.SettleLostRequest;
import com.pandora.borrowing.client.dto.SettleReturnRequest;
import com.pandora.borrowing.client.dto.SettleReturnResponse;
import com.pandora.borrowing.client.dto.UnpaidFineSummaryResponse;
import com.pandora.borrowing.client.dto.UpdateCopyStatusRequest;
import com.pandora.borrowing.domain.entity.Loan;
import com.pandora.borrowing.exception.BusinessException;
import com.pandora.borrowing.exception.DownstreamServiceException;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class DownstreamGateway {

    private final IdentityClient identityClient;
    private final CatalogClient catalogClient;
    private final FineClient fineClient;
    private final NotificationClient notificationClient;

    public CardValidationResponse validateCard(String cardNumber) {
        try {
            CardValidationResponse response = identityClient.validateCard(cardNumber);
            if (response == null) {
                throw new BusinessException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "IDENTITY_SERVICE_UNAVAILABLE",
                        "Identity service returned an empty card validation response"
                );
            }
            return response;
        } catch (DownstreamServiceException ex) {
            if (ex.getHttpStatus() == HttpStatus.NOT_FOUND.value()) {
                throw new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "CARD_NOT_FOUND",
                        "Member card not found: " + cardNumber
                );
            }
            log.error("Identity service error validating card {}: HTTP {} - {}", cardNumber, ex.getHttpStatus(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "IDENTITY_SERVICE_UNAVAILABLE",
                    "Unable to validate member card with identity-service"
            );
        } catch (FeignException ex) {
            log.error("Identity service unreachable while validating card {}: {}", cardNumber, ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "IDENTITY_SERVICE_UNAVAILABLE",
                    "Identity service is currently unreachable"
            );
        }
    }

    public CopyDetailResponse getCopyByBarcode(String barcode) {
        try {
            CopyDetailResponse response = catalogClient.getCopyByBarcode(barcode);
            if (response == null) {
                throw new BusinessException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "CATALOG_SERVICE_UNAVAILABLE",
                        "Catalog service returned an empty copy response"
                );
            }
            return response;
        } catch (DownstreamServiceException ex) {
            if (ex.getHttpStatus() == HttpStatus.NOT_FOUND.value()) {
                throw new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "COPY_NOT_FOUND",
                        "Physical book copy not found: " + barcode
                );
            }
            log.error("Catalog service error fetching copy {}: HTTP {} - {}", barcode, ex.getHttpStatus(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "CATALOG_SERVICE_UNAVAILABLE",
                    "Unable to retrieve book copy from catalog-inventory-service"
            );
        } catch (FeignException ex) {
            log.error("Catalog service unreachable fetching copy {}: {}", barcode, ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "CATALOG_SERVICE_UNAVAILABLE",
                    "Catalog service is currently unreachable"
            );
        }
    }

    public CopyDetailResponse updateCopyStatus(String barcode, String expectedCurrentStatus, String newStatus) {
        try {
            return catalogClient.updateCopyStatus(
                    barcode,
                    new UpdateCopyStatusRequest(expectedCurrentStatus, newStatus)
            );
        } catch (DownstreamServiceException ex) {
            if (ex.getHttpStatus() == HttpStatus.NOT_FOUND.value()) {
                throw new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "COPY_NOT_FOUND",
                        "Physical book copy not found: " + barcode
                );
            }
            if (ex.getHttpStatus() == HttpStatus.CONFLICT.value()) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "COPY_STATUS_CONFLICT",
                        "Book copy " + barcode + " status changed concurrently (expected " + expectedCurrentStatus + ")"
                );
            }
            log.error("Catalog service error updating copy {} ({} -> {}): HTTP {} - {}",
                    barcode, expectedCurrentStatus, newStatus, ex.getHttpStatus(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "CATALOG_SERVICE_UNAVAILABLE",
                    "Unable to update copy status in catalog-inventory-service"
            );
        } catch (FeignException ex) {
            log.error("Catalog service unreachable updating copy {}: {}", barcode, ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "CATALOG_SERVICE_UNAVAILABLE",
                    "Catalog service is currently unreachable"
            );
        }
    }

    public UnpaidFineSummaryResponse getUnpaidFineSummary(Long patronId) {
        try {
            UnpaidFineSummaryResponse response = fineClient.getUnpaidSummary(patronId);
            if (response == null) {
                throw new BusinessException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "FINE_SERVICE_UNAVAILABLE",
                        "Fine service returned an empty summary response"
                );
            }
            return response;
        } catch (DownstreamServiceException ex) {
            log.error("Fine service error checking unpaid summary for patron {}: HTTP {} - {}",
                    patronId, ex.getHttpStatus(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "FINE_SERVICE_UNAVAILABLE",
                    "Unable to verify unpaid fines with fine-penalty-service"
            );
        } catch (FeignException ex) {
            log.error("Fine service unreachable checking unpaid summary for patron {}: {}", patronId, ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "FINE_SERVICE_UNAVAILABLE",
                    "Fine service is currently unreachable"
            );
        }
    }

    public SettleReturnResponse settleReturn(SettleReturnRequest request) {
        try {
            SettleReturnResponse response = fineClient.settleReturn(request);
            if (response == null) {
                throw new BusinessException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "FINE_SERVICE_UNAVAILABLE",
                        "Fine service returned an empty settle-return response"
                );
            }
            return response;
        } catch (DownstreamServiceException ex) {
            log.error("Fine service error settling return for loan {}: HTTP {} - {}",
                    request.loanId(), ex.getHttpStatus(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "FINE_SERVICE_UNAVAILABLE",
                    "Unable to settle overdue fine with fine-penalty-service"
            );
        } catch (FeignException ex) {
            log.error("Fine service unreachable settling return for loan {}: {}", request.loanId(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "FINE_SERVICE_UNAVAILABLE",
                    "Fine service is currently unreachable; please retry check-in"
            );
        }
    }

    public SettleReturnResponse settleLost(SettleLostRequest request) {
        try {
            SettleReturnResponse response = fineClient.settleLost(request);
            if (response == null) {
                throw new BusinessException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "FINE_SERVICE_UNAVAILABLE",
                        "Fine service returned an empty settle-lost response"
                );
            }
            return response;
        } catch (DownstreamServiceException ex) {
            log.error("Fine service error settling lost book for loan {}: HTTP {} - {}",
                    request.loanId(), ex.getHttpStatus(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "FINE_SERVICE_UNAVAILABLE",
                    "Unable to settle lost-book fine with fine-penalty-service"
            );
        } catch (FeignException ex) {
            log.error("Fine service unreachable settling lost book for loan {}: {}", request.loanId(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "FINE_SERVICE_UNAVAILABLE",
                    "Fine service is currently unreachable; please retry reporting lost book"
            );
        }
    }

    public RevertSettlementResponse revertFineSettlement(Long loanId) {
        try {
            return fineClient.revertSettlement(loanId);
        } catch (DownstreamServiceException ex) {
            log.error("Fine service error reverting settlement for loan {}: HTTP {} - {}",
                    loanId, ex.getHttpStatus(), ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "FINE_SERVICE_UNAVAILABLE",
                    "Unable to revert fine settlement in fine-penalty-service"
            );
        } catch (FeignException ex) {
            log.error("Fine service unreachable reverting settlement for loan {}: {}", loanId, ex.getMessage());
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "FINE_SERVICE_UNAVAILABLE",
                    "Fine service is currently unreachable while reverting settlement"
            );
        }
    }

    public FinePolicyResponse getFinePolicyBestEffort() {
        try {
            return fineClient.getPolicy();
        } catch (Exception ex) {
            log.debug("Unable to fetch fine policy from S4 (falling back to cached/default policy): {}", ex.getMessage());
            return null;
        }
    }

    public void sendCheckoutNotificationBestEffort(Loan loan) {
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("loanId", loan.getId());
        vars.put("patronName", loan.getPatronName());
        vars.put("cardNumber", loan.getCardNumber());
        vars.put("bookTitle", loan.getBookTitle());
        vars.put("copyBarcode", loan.getCopyBarcode());
        vars.put("loanDate", loan.getLoanDate().toString());
        vars.put("dueDate", loan.getDueDate().toString());

        SendNotificationRequest payload = new SendNotificationRequest(
                loan.getPatronId(),
                loan.getPatronEmail(),
                loan.getPatronName(),
                BorrowingConstants.NOTIF_TYPE_LOAN_CHECKOUT,
                BorrowingConstants.NOTIF_CHANNEL_BOTH,
                "Xac nhan muon sach: " + loan.getBookTitle(),
                loan.getId(),
                "LOAN_CHECKOUT:LOAN_" + loan.getId(),
                vars
        );
        sendBestEffort(payload);
    }

    public void sendRenewalNotificationBestEffort(Loan loan) {
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("loanId", loan.getId());
        vars.put("patronName", loan.getPatronName());
        vars.put("cardNumber", loan.getCardNumber());
        vars.put("bookTitle", loan.getBookTitle());
        vars.put("copyBarcode", loan.getCopyBarcode());
        vars.put("newDueDate", loan.getDueDate().toString());
        vars.put("renewalCount", loan.getRenewalCount());
        vars.put("maxRenewals", BorrowingConstants.MAX_RENEWALS);

        SendNotificationRequest payload = new SendNotificationRequest(
                loan.getPatronId(),
                loan.getPatronEmail(),
                loan.getPatronName(),
                BorrowingConstants.NOTIF_TYPE_LOAN_RENEWED,
                BorrowingConstants.NOTIF_CHANNEL_BOTH,
                "Gia han sach thanh cong: " + loan.getBookTitle(),
                loan.getId(),
                "LOAN_RENEWED:LOAN_" + loan.getId() + ":R" + loan.getRenewalCount(),
                vars
        );
        sendBestEffort(payload);
    }

    private void sendBestEffort(SendNotificationRequest payload) {
        try {
            notificationClient.sendNotification(payload);
        } catch (Exception ex) {
            log.warn("Best-effort notification failed (type={}, dedupKey={}): {}",
                    payload.type(), payload.dedupKey(), ex.getMessage());
        }
    }
}
