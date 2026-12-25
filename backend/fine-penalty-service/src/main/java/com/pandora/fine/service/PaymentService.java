package com.pandora.fine.service;

import com.pandora.fine.common.TimeConstants;
import com.pandora.fine.dto.external.NotificationSendRequest;
import com.pandora.fine.dto.request.PayBatchFinesRequest;
import com.pandora.fine.dto.request.PayFineRequest;
import com.pandora.fine.dto.response.PayBatchFinesResponse;
import com.pandora.fine.dto.response.PayFineResponse;
import com.pandora.fine.entity.Fine;
import com.pandora.fine.entity.PaymentTransaction;
import com.pandora.fine.entity.PaymentTransactionItem;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.PaymentMethod;
import com.pandora.fine.exception.ApiException;
import com.pandora.fine.exception.CardExpiredException;
import com.pandora.fine.exception.CardNotFoundException;
import com.pandora.fine.integration.gateway.FineIntegrationGateway;
import com.pandora.fine.repository.FineRepository;
import com.pandora.fine.repository.PaymentTransactionItemRepository;
import com.pandora.fine.repository.PaymentTransactionRepository;
import com.pandora.fine.security.UserPrincipal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PaymentService {

    private static final DateTimeFormatter REF_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final FineRepository fineRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentTransactionItemRepository paymentTransactionItemRepository;
    private final FineIntegrationGateway integrationGateway;
    private final TransactionOperations transactionOperations;

    @Autowired
    public PaymentService(
            FineRepository fineRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentTransactionItemRepository paymentTransactionItemRepository,
            FineIntegrationGateway integrationGateway,
            TransactionOperations transactionOperations
    ) {
        this.fineRepository = fineRepository;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentTransactionItemRepository = paymentTransactionItemRepository;
        this.integrationGateway = integrationGateway;
        this.transactionOperations = transactionOperations != null
                ? transactionOperations
                : TransactionOperations.withoutTransaction();
    }

    public PaymentService(
            FineRepository fineRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentTransactionItemRepository paymentTransactionItemRepository,
            FineIntegrationGateway integrationGateway
    ) {
        this(fineRepository, paymentTransactionRepository, paymentTransactionItemRepository,
                integrationGateway, TransactionOperations.withoutTransaction());
    }

    /**
     * Collects single fine payment and safely unlocks the patron's card only AFTER the DB transaction commits (M5).
     * Per BACKEND_ALIGNMENT.md Section 8.2 & 8.3:
     * - Never rolls back a completed payment if S1 returns 422 CARD_EXPIRED_CANNOT_ACTIVATE or is unavailable.
     * - Never unlocks card or dispatches receipt email if the DB transaction fails to commit.
     * - Dispatches PAYMENT_RECEIPT to S5 on a best-effort basis after commit.
     */
    public PayFineResponse payFine(Long fineId, PayFineRequest request, Authentication authentication) {
        String cashierUsername = extractCashierUsername(authentication);
        String referenceCode = resolveReferenceCode(request.paymentMethod(), request.referenceCode());

        CommittedPayment committed = Objects.requireNonNull(transactionOperations.execute(status -> {
            Fine fine = fineRepository.findById(fineId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FINE_NOT_FOUND",
                            "Fine not found with id: " + fineId));

            validatePayableFine(fine);

            if (paymentTransactionRepository.findByReferenceCode(referenceCode).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_PAYMENT_REFERENCE",
                        "Payment reference code already exists: " + referenceCode);
            }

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

            paymentTransactionItemRepository.save(PaymentTransactionItem.builder()
                    .transaction(savedTx)
                    .fine(fine)
                    .amountPaid(fine.getAmount())
                    .build());

            long remainingUnpaidCount = fineRepository.countByPatronIdAndStatus(fine.getPatronId(), FineStatus.UNPAID);
            return new CommittedPayment(
                    savedTx,
                    List.of(fine),
                    fine.getPatronId(),
                    fine.getCardNumber(),
                    remainingUnpaidCount
            );
        }));

        // External HTTP calls strictly execute AFTER DB commit completes (M5)
        UnlockResult unlock = performCardUnlockAfterCommit(
                committed.cardNumber(),
                committed.tx().getId(),
                committed.remainingUnpaidCount()
        );
        sendPaymentReceiptBestEffort(committed.fines(), committed.tx(), unlock.cardUnlocked(), unlock.unlockNote());

        Fine fine = committed.fines().get(0);
        PaymentTransaction savedTx = committed.tx();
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
                unlock.remainingUnpaidCount(),
                unlock.cardUnlocked(),
                unlock.unlockNote()
        );
    }

    /**
     * Atomically collects multiple fines for the same patron in ONE payment transaction and ONE referenceCode.
     * External HTTP calls (S1 card unlock, S5 receipt email) run strictly after DB commit (M5).
     */
    public PayBatchFinesResponse payBatchFines(PayBatchFinesRequest request, Authentication authentication) {
        Set<Long> uniqueFineIds = new LinkedHashSet<>(request.fineIds());
        if (uniqueFineIds.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_FINE_LIST",
                    "At least one fine ID is required for batch payment");
        }

        String cashierUsername = extractCashierUsername(authentication);
        String referenceCode = resolveReferenceCode(request.paymentMethod(), request.referenceCode());

        CommittedPayment committed = Objects.requireNonNull(transactionOperations.execute(status -> {
            Map<Long, Fine> loadedById = fineRepository.findAllById(uniqueFineIds).stream()
                    .collect(Collectors.toMap(Fine::getId, Function.identity()));

            List<Fine> fines = new ArrayList<>(uniqueFineIds.size());
            for (Long fineId : uniqueFineIds) {
                Fine fine = loadedById.get(fineId);
                if (fine == null) {
                    throw new ApiException(HttpStatus.NOT_FOUND, "FINE_NOT_FOUND",
                            "Fine not found with id: " + fineId);
                }
                fines.add(fine);
            }

            Long patronId = fines.get(0).getPatronId();
            String cardNumber = fines.get(0).getCardNumber();
            long totalAmount = 0L;

            // Validate EVERY fine before mutating any row so batch payment is strictly all-or-nothing
            for (Fine fine : fines) {
                if (!patronId.equals(fine.getPatronId())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "MIXED_PATRON_FINES",
                            "All fines in a batch payment must belong to the same patron");
                }
                validatePayableFine(fine);
                totalAmount += fine.getAmount();
            }

            if (paymentTransactionRepository.findByReferenceCode(referenceCode).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_PAYMENT_REFERENCE",
                        "Payment reference code already exists: " + referenceCode);
            }

            OffsetDateTime paidAt = TimeConstants.now();

            for (Fine fine : fines) {
                fine.setStatus(FineStatus.PAID);
            }
            fineRepository.saveAll(fines);

            PaymentTransaction tx = PaymentTransaction.builder()
                    .fine(fines.size() == 1 ? fines.get(0) : null)
                    .patronId(patronId)
                    .cardNumber(cardNumber)
                    .amountPaid(totalAmount)
                    .paymentMethod(request.paymentMethod())
                    .referenceCode(referenceCode)
                    .cashierUsername(cashierUsername)
                    .paidAt(paidAt)
                    .build();
            PaymentTransaction savedTx = paymentTransactionRepository.save(tx);

            List<PaymentTransactionItem> items = fines.stream()
                    .map(fine -> PaymentTransactionItem.builder()
                            .transaction(savedTx)
                            .fine(fine)
                            .amountPaid(fine.getAmount())
                            .build())
                    .toList();
            paymentTransactionItemRepository.saveAll(items);

            long remainingUnpaidCount = fineRepository.countByPatronIdAndStatus(patronId, FineStatus.UNPAID);
            return new CommittedPayment(savedTx, fines, patronId, cardNumber, remainingUnpaidCount);
        }));

        // External HTTP calls strictly execute AFTER DB commit completes (M5)
        UnlockResult unlock = performCardUnlockAfterCommit(
                committed.cardNumber(),
                committed.tx().getId(),
                committed.remainingUnpaidCount()
        );
        sendPaymentReceiptBestEffort(committed.fines(), committed.tx(), unlock.cardUnlocked(), unlock.unlockNote());

        PaymentTransaction savedTx = committed.tx();
        List<Fine> fines = committed.fines();
        return new PayBatchFinesResponse(
                savedTx.getId(),
                fines.stream().map(Fine::getId).toList(),
                fines.stream().map(Fine::getLoanId).toList(),
                committed.patronId(),
                committed.cardNumber(),
                savedTx.getAmountPaid(),
                fines.size(),
                savedTx.getPaymentMethod(),
                savedTx.getReferenceCode(),
                savedTx.getCashierUsername(),
                savedTx.getPaidAt(),
                unlock.remainingUnpaidCount(),
                unlock.cardUnlocked(),
                unlock.unlockNote()
        );
    }

    private void validatePayableFine(Fine fine) {
        if (fine.getStatus() != FineStatus.UNPAID) {
            throw new ApiException(HttpStatus.CONFLICT, "FINE_ALREADY_SETTLED",
                    "Fine " + fine.getId() + " has already been settled (status=" + fine.getStatus() + ")");
        }
        if (fine.getReturnedDate() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "LOAN_NOT_RETURNED",
                    "Overdue book (" + fine.getCopyBarcode() + ") must be checked in before paying fine " + fine.getId());
        }
    }

    private UnlockResult performCardUnlockAfterCommit(String cardNumber, Long txId, long remainingUnpaidCount) {
        boolean cardUnlocked = false;
        String unlockNote = null;

        if (remainingUnpaidCount == 0L) {
            try {
                var cardResponse = integrationGateway.unlockCard(cardNumber);
                if (cardResponse == null || "ACTIVE".equalsIgnoreCase(cardResponse.status())) {
                    cardUnlocked = true;
                } else {
                    cardUnlocked = false;
                    unlockNote = "MANUAL_LOCK_REMAINS";
                }
            } catch (CardExpiredException ex) {
                log.warn("Payment tx={} succeeded, but card {} is EXPIRED and cannot be activated", txId, cardNumber);
                unlockNote = "CARD_EXPIRED";
            } catch (CardNotFoundException ex) {
                log.warn("Payment tx={} succeeded, but card {} was not found in S1", txId, cardNumber);
                unlockNote = "CARD_NOT_FOUND";
            } catch (Exception ex) {
                log.warn("Payment tx={} succeeded, but failed to activate card {} via S1: {}",
                        txId, cardNumber, ex.getMessage());
                unlockNote = "IDENTITY_SERVICE_UNAVAILABLE";
            }
        } else {
            unlockNote = "REMAINING_UNPAID_FINES";
        }
        return new UnlockResult(remainingUnpaidCount, cardUnlocked, unlockNote);
    }

    private void sendPaymentReceiptBestEffort(
            List<Fine> fines, PaymentTransaction tx, boolean cardUnlocked, String unlockNote) {
        Fine primary = fines.get(0);
        String combinedTitles = fines.stream()
                .map(Fine::getBookTitle)
                .distinct()
                .collect(Collectors.joining("; "));
        String combinedBarcodes = fines.stream()
                .map(Fine::getCopyBarcode)
                .distinct()
                .collect(Collectors.joining(", "));

        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("patronName", primary.getPatronName());
        variables.put("cardNumber", primary.getCardNumber());
        variables.put("bookTitle", combinedTitles);
        variables.put("copyBarcode", combinedBarcodes);
        variables.put("fineCount", fines.size());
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
                primary.getPatronId(),
                primary.getPatronEmail(),
                primary.getPatronName(),
                "PAYMENT_RECEIPT",
                "BOTH",
                "Biên lai thu tiền phạt thư viện Pandora (" + tx.getReferenceCode() + ")",
                primary.getLoanId(),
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

    private record CommittedPayment(
            PaymentTransaction tx,
            List<Fine> fines,
            Long patronId,
            String cardNumber,
            long remainingUnpaidCount
    ) {
    }

    private record UnlockResult(long remainingUnpaidCount, boolean cardUnlocked, String unlockNote) {
    }
}
