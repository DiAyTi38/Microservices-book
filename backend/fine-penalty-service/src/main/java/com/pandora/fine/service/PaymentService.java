package com.pandora.fine.service;

import com.pandora.fine.common.TimeConstants;
import com.pandora.fine.dto.external.NotificationSendRequest;
import com.pandora.fine.dto.request.PayFineRequest;
import com.pandora.fine.dto.response.PayFineResponse;
import com.pandora.fine.entity.Fine;
import com.pandora.fine.entity.PaymentTransaction;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.PaymentMethod;
import com.pandora.fine.exception.ApiException;
import com.pandora.fine.exception.CardExpiredException;
import com.pandora.fine.exception.CardNotFoundException;
import com.pandora.fine.integration.gateway.FineIntegrationGateway;
import com.pandora.fine.repository.FineRepository;
import com.pandora.fine.repository.PaymentTransactionRepository;
import com.pandora.fine.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final DateTimeFormatter REF_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final FineRepository fineRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final FineIntegrationGateway integrationGateway;

    /**
     * Collects fine payment and safely unlocks the patron's card only when all unpaid fines are cleared.
     * Per BACKEND_ALIGNMENT.md Section 8.2 & 8.3:
     * - Never rolls back a completed payment if S1 returns 422 CARD_EXPIRED_CANNOT_ACTIVATE or is unavailable.
     * - Dispatches PAYMENT_RECEIPT to S5 on a best-effort basis.
     */
    @Transactional
    public PayFineResponse payFine(Long fineId, PayFineRequest request, Authentication authentication) {
        Fine fine = fineRepository.findById(fineId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FINE_NOT_FOUND",
                        "Fine not found with id: " + fineId));

        if (fine.getStatus() != FineStatus.UNPAID) {
            throw new ApiException(HttpStatus.CONFLICT, "FINE_ALREADY_SETTLED",
                    "Fine " + fineId + " has already been settled (status=" + fine.getStatus() + ")");
        }

        if (fine.getReturnedDate() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "LOAN_NOT_RETURNED",
                    "Overdue book (" + fine.getCopyBarcode() + ") must be checked in before paying fine " + fineId);
        }

        String referenceCode = resolveReferenceCode(request.paymentMethod(), request.referenceCode());
        if (paymentTransactionRepository.findByReferenceCode(referenceCode).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_PAYMENT_REFERENCE",
                    "Payment reference code already exists: " + referenceCode);
        }

        String cashierUsername = extractCashierUsername(authentication);
        OffsetDateTime paidAt = TimeConstants.now();

        fine.setStatus(FineStatus.PAID);
        fineRepository.save(fine);

        PaymentTransaction tx = PaymentTransaction.builder()
                .fine(fine)
                .patronId(fine.getPatronId())
                .cardNumber(fine.getCardNumber())
                .amountPaid(fine.getAmount())
                .paymentMethod(request.paymentMethod())
                .referenceCode(referenceCode)
                .cashierUsername(cashierUsername)
                .paidAt(paidAt)
                .build();
        PaymentTransaction savedTx = paymentTransactionRepository.save(tx);

        long remainingUnpaidCount = fineRepository.countByPatronIdAndStatus(fine.getPatronId(), FineStatus.UNPAID);
        boolean cardUnlocked = false;
        String unlockNote = null;

        if (remainingUnpaidCount == 0L) {
            try {
                integrationGateway.unlockCard(fine.getCardNumber());
                cardUnlocked = true;
            } catch (CardExpiredException ex) {
                log.warn("Payment tx={} succeeded for fine={}, but card {} is EXPIRED and cannot be activated",
                        savedTx.getId(), fine.getId(), fine.getCardNumber());
                unlockNote = "CARD_EXPIRED";
            } catch (CardNotFoundException ex) {
                log.warn("Payment tx={} succeeded for fine={}, but card {} was not found in S1",
                        savedTx.getId(), fine.getId(), fine.getCardNumber());
                unlockNote = "CARD_NOT_FOUND";
            } catch (Exception ex) {
                log.warn("Payment tx={} succeeded for fine={}, but failed to activate card {} via S1: {}",
                        savedTx.getId(), fine.getId(), fine.getCardNumber(), ex.getMessage());
                unlockNote = "IDENTITY_SERVICE_UNAVAILABLE";
            }
        } else {
            unlockNote = "REMAINING_UNPAID_FINES";
        }

        sendPaymentReceiptBestEffort(fine, savedTx, cardUnlocked, unlockNote);

        return new PayFineResponse(
                savedTx.getId(),
                fine.getId(),
                fine.getLoanId(),
                fine.getPatronId(),
                fine.getCardNumber(),
                savedTx.getAmountPaid(),
                savedTx.getPaymentMethod(),
                savedTx.getReferenceCode(),
                savedTx.getCashierUsername(),
                savedTx.getPaidAt(),
                fine.getStatus(),
                remainingUnpaidCount,
                cardUnlocked,
                unlockNote
        );
    }

    private void sendPaymentReceiptBestEffort(
            Fine fine, PaymentTransaction tx, boolean cardUnlocked, String unlockNote) {
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("patronName", fine.getPatronName());
        variables.put("cardNumber", fine.getCardNumber());
        variables.put("bookTitle", fine.getBookTitle());
        variables.put("copyBarcode", fine.getCopyBarcode());
        variables.put("amountPaid", tx.getAmountPaid());
        variables.put("paymentMethod", tx.getPaymentMethod().name());
        variables.put("referenceCode", tx.getReferenceCode());
        variables.put("cashierUsername", tx.getCashierUsername());
        variables.put("paidAt", tx.getPaidAt().toString());
        variables.put("cardUnlocked", cardUnlocked);
        if (unlockNote != null) {
            variables.put("unlockNote", unlockNote);
        }

        NotificationSendRequest notification = new NotificationSendRequest(
                fine.getPatronId(),
                fine.getPatronEmail(),
                fine.getPatronName(),
                "PAYMENT_RECEIPT",
                "BOTH",
                "Biên lai thu tiền phạt thư viện Pandora (" + tx.getReferenceCode() + ")",
                fine.getLoanId(),
                "PAYMENT_RECEIPT:TX_" + tx.getId(),
                variables
        );
        integrationGateway.sendNotificationBestEffort(notification);
    }

    private String resolveReferenceCode(PaymentMethod method, String provided) {
        if (provided != null && !provided.isBlank()) {
            return provided.trim();
        }
        String datePart = TimeConstants.today().format(REF_DATE_FMT);
        String randomPart = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return method.name() + "-" + datePart + "-" + randomPart;
    }

    private String extractCashierUsername(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal.username();
        }
        return authentication != null ? authentication.getName() : "system";
    }
}
