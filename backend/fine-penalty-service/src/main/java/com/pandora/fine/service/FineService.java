package com.pandora.fine.service;

import com.pandora.fine.common.PagedResponse;
import com.pandora.fine.common.TimeConstants;
import com.pandora.fine.dto.request.CalculateFineRequest;
import com.pandora.fine.dto.request.SettleLostRequest;
import com.pandora.fine.dto.request.SettleReturnRequest;
import com.pandora.fine.dto.request.WaiveFineRequest;
import com.pandora.fine.dto.response.BatchPatronSummaryResponse;
import com.pandora.fine.dto.response.CalculateFineResponse;
import com.pandora.fine.dto.response.DashboardStatsResponse;
import com.pandora.fine.dto.response.FinePolicyResponse;
import com.pandora.fine.dto.response.FineResponse;
import com.pandora.fine.dto.response.JobExecutionLogResponse;
import com.pandora.fine.dto.response.RevertSettlementResponse;
import com.pandora.fine.dto.response.SettleReturnResponse;
import com.pandora.fine.dto.response.UnpaidSummaryResponse;
import com.pandora.fine.dto.response.WaiveFineResponse;
import com.pandora.fine.entity.Fine;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.FineType;
import com.pandora.fine.exception.ApiException;
import com.pandora.fine.exception.CardExpiredException;
import com.pandora.fine.exception.CardNotFoundException;
import com.pandora.fine.integration.gateway.FineIntegrationGateway;
import com.pandora.fine.repository.FineRepository;
import com.pandora.fine.repository.JobExecutionLogRepository;
import com.pandora.fine.repository.PaymentTransactionRepository;
import com.pandora.fine.security.UserPrincipal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
public class FineService {

    private final FineRepository fineRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final JobExecutionLogRepository jobExecutionLogRepository;
    private final FineCalculator fineCalculator;
    private final FineIntegrationGateway integrationGateway;
    private final TransactionOperations transactionOperations;

    @Autowired
    public FineService(
            FineRepository fineRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            JobExecutionLogRepository jobExecutionLogRepository,
            FineCalculator fineCalculator,
            FineIntegrationGateway integrationGateway,
            TransactionOperations transactionOperations
    ) {
        this.fineRepository = fineRepository;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.jobExecutionLogRepository = jobExecutionLogRepository;
        this.fineCalculator = fineCalculator;
        this.integrationGateway = integrationGateway;
        this.transactionOperations = transactionOperations != null
                ? transactionOperations
                : TransactionOperations.withoutTransaction();
    }

    public FineService(
            FineRepository fineRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            JobExecutionLogRepository jobExecutionLogRepository,
            FineCalculator fineCalculator,
            FineIntegrationGateway integrationGateway
    ) {
        this(fineRepository, paymentTransactionRepository, jobExecutionLogRepository,
                fineCalculator, integrationGateway, TransactionOperations.withoutTransaction());
    }

    public FinePolicyResponse getPolicy() {
        return fineCalculator.getPolicy();
    }

    public CalculateFineResponse calculatePreview(CalculateFineRequest request) {
        LocalDate referenceDate = request.referenceDate() != null
                ? request.referenceDate()
                : TimeConstants.today();
        FineCalculator.CalculationResult calc = fineCalculator.calculate(request.dueDate(), referenceDate);
        return new CalculateFineResponse(
                request.dueDate(),
                referenceDate,
                calc.daysLate(),
                calc.effectiveState(),
                calc.billableDays(),
                calc.dailyRate(),
                calc.amount(),
                calc.cardLockRequired()
        );
    }

    /**
     * Synchronous settlement called by borrowing-reservation-service (S3) during check-in
     * before library closing time (22:00). Freezes daysLate & amount based on returnedDate.
     * External S1 lockCard call executes strictly AFTER the DB transaction commits (M5).
     */
    public SettleReturnResponse settleReturn(SettleReturnRequest request) {
        FineCalculator.CalculationResult calc = fineCalculator.calculate(request.dueDate(), request.returnedDate());

        CommittedSettlement committed = Objects.requireNonNull(transactionOperations.execute(status -> {
            Fine existing = fineRepository.findByLoanId(request.loanId()).orElse(null);

            if (!calc.isFineable()) {
                if (existing != null) {
                    if (existing.getReturnedDate() == null) {
                        existing.setReturnedDate(request.returnedDate());
                        fineRepository.save(existing);
                    }
                    return new CommittedSettlement(
                            new SettleReturnResponse(
                                    existing.getId(),
                                    existing.getLoanId(),
                                    existing.getDaysLate(),
                                    existing.getAmount(),
                                    existing.getStatus().name()
                            ),
                            false,
                            null
                    );
                }
                return new CommittedSettlement(
                        new SettleReturnResponse(null, request.loanId(), calc.daysLate(), 0L, "NO_FINE"),
                        false,
                        null
                );
            }

            OffsetDateTime now = TimeConstants.now();
            if (existing != null) {
                if (existing.getStatus() != FineStatus.UNPAID) {
                    if (existing.getReturnedDate() == null) {
                        existing.setReturnedDate(request.returnedDate());
                        fineRepository.save(existing);
                    }
                    return new CommittedSettlement(
                            new SettleReturnResponse(
                                    existing.getId(),
                                    existing.getLoanId(),
                                    existing.getDaysLate(),
                                    existing.getAmount(),
                                    existing.getStatus().name()
                            ),
                            false,
                            null
                    );
                }

                existing.setReturnedDate(request.returnedDate());
                existing.setDaysLate(calc.daysLate());
                existing.setDailyRate(calc.dailyRate());
                existing.setAmount(calc.amount());
                existing.setLastCalculatedAt(now);
                existing.setCardNumber(request.cardNumber());
                existing.setPatronName(request.patronName());
                existing.setPatronEmail(request.patronEmail());
                existing.setBookTitle(request.bookTitle());
                existing.setCopyBarcode(request.copyBarcode());
                Fine saved = fineRepository.save(existing);
                return new CommittedSettlement(
                        new SettleReturnResponse(
                                saved.getId(),
                                saved.getLoanId(),
                                saved.getDaysLate(),
                                saved.getAmount(),
                                saved.getStatus().name()
                        ),
                        false,
                        null
                );
            }

            Fine newFine = Fine.builder()
                    .loanId(request.loanId())
                    .patronId(request.patronId())
                    .cardNumber(request.cardNumber())
                    .patronName(request.patronName())
                    .patronEmail(request.patronEmail())
                    .bookTitle(request.bookTitle())
                    .copyBarcode(request.copyBarcode())
                    .dueDate(request.dueDate())
                    .returnedDate(request.returnedDate())
                    .daysLate(calc.daysLate())
                    .dailyRate(calc.dailyRate())
                    .replacementFee(0L)
                    .amount(calc.amount())
                    .fineType(FineType.OVERDUE)
                    .status(FineStatus.UNPAID)
                    .lastCalculatedAt(now)
                    .build();
            Fine saved = fineRepository.save(newFine);

            return new CommittedSettlement(
                    new SettleReturnResponse(
                            saved.getId(),
                            saved.getLoanId(),
                            saved.getDaysLate(),
                            saved.getAmount(),
                            saved.getStatus().name()
                    ),
                    calc.cardLockRequired(),
                    saved.getCardNumber()
            );
        }));

        if (committed.lockCardAfterCommit() && committed.cardNumber() != null) {
            try {
                integrationGateway.lockCardForOverdue(committed.cardNumber());
            } catch (Exception ex) {
                log.warn("Failed to lock card {} during settle-return for loan {}: {}",
                        committed.cardNumber(), request.loanId(), ex.getMessage());
            }
        }

        return committed.response();
    }

    /**
     * Synchronous settlement called by borrowing-reservation-service (S3) when a book is reported LOST.
     * Freezes overdue fine + book replacement fee and sets returnedDate = lostDate so cashier can pay or waive.
     * External S1 lockCard call executes strictly AFTER the DB transaction commits (M5).
     */
    public SettleReturnResponse settleLost(SettleLostRequest request) {
        FineCalculator.CalculationResult calc = fineCalculator.calculate(request.dueDate(), request.lostDate());
        long replacementFee = Math.max(0L, request.replacementFee() != null ? request.replacementFee() : 0L);
        long totalAmount = calc.amount() + replacementFee;

        CommittedSettlement committed = Objects.requireNonNull(transactionOperations.execute(status -> {
            Fine existing = fineRepository.findByLoanId(request.loanId()).orElse(null);

            if (totalAmount == 0L) {
                if (existing != null) {
                    if (existing.getReturnedDate() == null) {
                        existing.setReturnedDate(request.lostDate());
                        fineRepository.save(existing);
                    }
                    return new CommittedSettlement(
                            new SettleReturnResponse(
                                    existing.getId(),
                                    existing.getLoanId(),
                                    existing.getDaysLate(),
                                    existing.getAmount(),
                                    existing.getStatus().name()
                            ),
                            false,
                            null
                    );
                }
                return new CommittedSettlement(
                        new SettleReturnResponse(null, request.loanId(), calc.daysLate(), 0L, "NO_FINE"),
                        false,
                        null
                );
            }

            OffsetDateTime now = TimeConstants.now();
            Fine saved;
            if (existing != null) {
                if (existing.getStatus() != FineStatus.UNPAID) {
                    if (existing.getReturnedDate() == null) {
                        existing.setReturnedDate(request.lostDate());
                        fineRepository.save(existing);
                    }
                    return new CommittedSettlement(
                            new SettleReturnResponse(
                                    existing.getId(),
                                    existing.getLoanId(),
                                    existing.getDaysLate(),
                                    existing.getAmount(),
                                    existing.getStatus().name()
                            ),
                            false,
                            null
                    );
                }

                existing.setReturnedDate(request.lostDate());
                existing.setDaysLate(calc.daysLate());
                existing.setDailyRate(calc.dailyRate());
                existing.setReplacementFee(replacementFee);
                existing.setAmount(totalAmount);
                existing.setFineType(FineType.LOST_BOOK);
                existing.setLastCalculatedAt(now);
                existing.setCardNumber(request.cardNumber());
                existing.setPatronName(request.patronName());
                existing.setPatronEmail(request.patronEmail());
                existing.setBookTitle(request.bookTitle());
                existing.setCopyBarcode(request.copyBarcode());
                saved = fineRepository.save(existing);
            } else {
                Fine newFine = Fine.builder()
                        .loanId(request.loanId())
                        .patronId(request.patronId())
                        .cardNumber(request.cardNumber())
                        .patronName(request.patronName())
                        .patronEmail(request.patronEmail())
                        .bookTitle(request.bookTitle())
                        .copyBarcode(request.copyBarcode())
                        .dueDate(request.dueDate())
                        .returnedDate(request.lostDate())
                        .daysLate(calc.daysLate())
                        .dailyRate(calc.dailyRate())
                        .replacementFee(replacementFee)
                        .amount(totalAmount)
                        .fineType(FineType.LOST_BOOK)
                        .status(FineStatus.UNPAID)
                        .lastCalculatedAt(now)
                        .build();
                saved = fineRepository.save(newFine);
            }

            return new CommittedSettlement(
                    new SettleReturnResponse(
                            saved.getId(),
                            saved.getLoanId(),
                            saved.getDaysLate(),
                            saved.getAmount(),
                            saved.getStatus().name()
                    ),
                    true,
                    saved.getCardNumber()
            );
        }));

        if (committed.lockCardAfterCommit() && committed.cardNumber() != null) {
            try {
                integrationGateway.lockCardForLostBook(committed.cardNumber());
            } catch (Exception ex) {
                log.warn("Failed to lock card {} during settle-lost for loan {}: {}",
                        committed.cardNumber(), request.loanId(), ex.getMessage());
            }
        }

        return committed.response();
    }

    /**
     * Saga compensating action called by borrowing-reservation-service (S3) when check-in or report-lost
     * fails to persist the loan closure AFTER S4 already committed settle-return/settle-lost (M1).
     * Idempotent: safe to retry multiple times from S3's compensation outbox.
     */
    public RevertSettlementResponse revertSettlement(Long loanId) {
        CommittedRevert committed = Objects.requireNonNull(transactionOperations.execute(status -> {
            Fine existing = fineRepository.findByLoanId(loanId).orElse(null);
            if (existing == null) {
                return new CommittedRevert(loanId, null, "NO_OP", false, null);
            }
            if (existing.getStatus() != FineStatus.UNPAID) {
                return new CommittedRevert(loanId, existing.getId(), "ALREADY_SETTLED", false, null);
            }

            if (existing.getFineType() == FineType.LOST_BOOK) {
                FineCalculator.CalculationResult overdueCalc =
                        fineCalculator.calculate(existing.getDueDate(), TimeConstants.today());
                if (overdueCalc.isFineable()) {
                    existing.setFineType(FineType.OVERDUE);
                    existing.setReplacementFee(0L);
                    existing.setDaysLate(overdueCalc.daysLate());
                    existing.setDailyRate(overdueCalc.dailyRate());
                    existing.setAmount(overdueCalc.amount());
                    existing.setReturnedDate(null);
                    existing.setLastCalculatedAt(TimeConstants.now());
                    fineRepository.save(existing);
                    return new CommittedRevert(loanId, existing.getId(), "REVERTED_TO_OPEN_OVERDUE", false, null);
                }

                Long patronId = existing.getPatronId();
                String cardNumber = existing.getCardNumber();
                Long fineId = existing.getId();
                fineRepository.delete(existing);
                fineRepository.flush();
                long remainingUnpaid = fineRepository.countByPatronIdAndStatus(patronId, FineStatus.UNPAID);
                return new CommittedRevert(loanId, fineId, "DELETED_NEW_FINE", remainingUnpaid == 0L, cardNumber);
            }

            if (existing.getReturnedDate() != null) {
                existing.setReturnedDate(null);
                existing.setLastCalculatedAt(TimeConstants.now());
                fineRepository.save(existing);
                return new CommittedRevert(loanId, existing.getId(), "REVERTED_RETURNED_DATE", false, null);
            }

            return new CommittedRevert(loanId, existing.getId(), "ALREADY_OPEN", false, null);
        }));

        boolean cardUnlocked = false;
        if (committed.unlockCardAfterCommit() && committed.cardNumber() != null) {
            try {
                var cardResponse = integrationGateway.unlockCard(committed.cardNumber());
                cardUnlocked = (cardResponse == null || "ACTIVE".equalsIgnoreCase(cardResponse.status()));
            } catch (Exception ex) {
                log.warn("Reverted settlement for loan {}, but failed to unlock card {}: {}",
                        loanId, committed.cardNumber(), ex.getMessage());
            }
        }

        return new RevertSettlementResponse(
                committed.loanId(),
                committed.fineId(),
                committed.outcome(),
                cardUnlocked
        );
    }

    @Transactional(readOnly = true)
    public List<FineResponse> getPatronFines(Long patronId, FineStatus status, Authentication authentication) {
        enforcePatronOwnership(patronId, authentication);
        List<Fine> fines = (status != null)
                ? fineRepository.findByPatronIdAndStatusOrderByCreatedAtDesc(patronId, status)
                : fineRepository.findByPatronIdOrderByCreatedAtDesc(patronId);
        return fines.stream().map(FineResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UnpaidSummaryResponse getUnpaidSummary(Long patronId, Authentication authentication) {
        enforcePatronOwnership(patronId, authentication);
        long unpaidCount = fineRepository.countByPatronIdAndStatus(patronId, FineStatus.UNPAID);
        long totalUnpaidAmount = fineRepository.sumAmountByPatronIdAndStatus(patronId, FineStatus.UNPAID);
        return new UnpaidSummaryResponse(patronId, unpaidCount, totalUnpaidAmount);
    }

    @Transactional(readOnly = true)
    public BatchPatronSummaryResponse getBatchPatronSummaries(List<Long> patronIds) {
        Map<Long, Long> summaries = new LinkedHashMap<>();
        for (Long patronId : patronIds) {
            if (patronId != null) {
                summaries.put(patronId, 0L);
            }
        }
        if (!summaries.isEmpty()) {
            List<FineRepository.PatronFineTotalProjection> rows =
                    fineRepository.sumAmountByPatronIdsAndStatus(summaries.keySet(), FineStatus.UNPAID);
            for (FineRepository.PatronFineTotalProjection row : rows) {
                summaries.put(row.getPatronId(), row.getTotalAmount() != null ? row.getTotalAmount() : 0L);
            }
        }
        return new BatchPatronSummaryResponse(summaries);
    }

    @Transactional(readOnly = true)
    public PagedResponse<FineResponse> searchFines(
            FineStatus status, Long patronId, String cardNumber, Pageable pageable) {
        String normalizedCard = (cardNumber != null && !cardNumber.isBlank()) ? cardNumber.trim() : null;
        Page<FineResponse> page = fineRepository
                .searchFines(status, patronId, normalizedCard, pageable)
                .map(FineResponse::from);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public FineResponse getFineById(Long fineId) {
        Fine fine = fineRepository.findById(fineId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FINE_NOT_FOUND",
                        "Fine not found with id: " + fineId));
        return FineResponse.from(fine);
    }

    /**
     * Waives an unpaid fine and unlocks the patron's card strictly AFTER the DB transaction commits (M5).
     */
    public WaiveFineResponse waiveFine(Long fineId, WaiveFineRequest request, Authentication authentication) {
        String actor = extractActor(authentication);

        CommittedWaive committed = Objects.requireNonNull(transactionOperations.execute(status -> {
            Fine fine = fineRepository.findById(fineId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FINE_NOT_FOUND",
                            "Fine not found with id: " + fineId));

            if (fine.getStatus() != FineStatus.UNPAID) {
                throw new ApiException(HttpStatus.CONFLICT, "FINE_ALREADY_SETTLED",
                        "Fine " + fineId + " is already in status " + fine.getStatus());
            }

            if (fine.getReturnedDate() == null) {
                throw new ApiException(HttpStatus.CONFLICT, "LOAN_NOT_RETURNED",
                        "Overdue book (" + fine.getCopyBarcode() + ") must be checked in before waiving fine " + fineId);
            }

            fine.setStatus(FineStatus.WAIVED);
            Fine saved = fineRepository.save(fine);
            log.info("Fine {} waived by {} with reason: {}", fineId, actor, request.reason());

            long remainingUnpaid = fineRepository.countByPatronIdAndStatus(saved.getPatronId(), FineStatus.UNPAID);
            return new CommittedWaive(FineResponse.from(saved), saved.getCardNumber(), remainingUnpaid);
        }));

        boolean cardUnlocked = false;
        String unlockNote = null;

        if (committed.remainingUnpaid() == 0L) {
            try {
                var cardResponse = integrationGateway.unlockCard(committed.cardNumber());
                if (cardResponse == null || "ACTIVE".equalsIgnoreCase(cardResponse.status())) {
                    cardUnlocked = true;
                } else {
                    cardUnlocked = false;
                    unlockNote = "MANUAL_LOCK_REMAINS";
                }
            } catch (CardExpiredException ex) {
                unlockNote = "CARD_EXPIRED";
            } catch (CardNotFoundException ex) {
                log.warn("Fine {} waived but card {} was not found in S1", fineId, committed.cardNumber());
                unlockNote = "CARD_NOT_FOUND";
            } catch (Exception ex) {
                log.warn("Fine {} waived but failed to unlock card {}: {}",
                        fineId, committed.cardNumber(), ex.getMessage());
                unlockNote = "IDENTITY_SERVICE_UNAVAILABLE";
            }
        } else {
            unlockNote = "REMAINING_UNPAID_FINES";
        }

        return new WaiveFineResponse(committed.fineResponse(), committed.remainingUnpaid(), cardUnlocked, unlockNote);
    }

    @Transactional(readOnly = true)
    public DashboardStatsResponse getDashboardStats() {
        LocalDate today = TimeConstants.today();
        OffsetDateTime startOfDay = today.atStartOfDay(TimeConstants.VN_ZONE).toOffsetDateTime();
        OffsetDateTime endOfDay = today.plusDays(1).atStartOfDay(TimeConstants.VN_ZONE).toOffsetDateTime();

        long totalUnpaidAmount = fineRepository.sumAmountByStatus(FineStatus.UNPAID);
        long unpaidFineCount = fineRepository.countByStatus(FineStatus.UNPAID);
        long delinquentPatronCount = fineRepository.countDistinctPatronsByStatus(FineStatus.UNPAID);
        long totalCollectedToday = paymentTransactionRepository.sumCollectedBetween(startOfDay, endOfDay);
        long paymentsTodayCount = paymentTransactionRepository.countByPaidAtGreaterThanEqualAndPaidAtLessThan(startOfDay, endOfDay);
        long totalCollectedAllTime = paymentTransactionRepository.sumTotalCollected();
        long waivedFineCount = fineRepository.countByStatus(FineStatus.WAIVED);

        JobExecutionLogResponse lastScanJob = jobExecutionLogRepository
                .findFirstByJobNameOrderByExecutedAtDesc(OverdueScanService.JOB_NAME)
                .map(JobExecutionLogResponse::from)
                .orElse(null);

        return new DashboardStatsResponse(
                totalUnpaidAmount,
                unpaidFineCount,
                delinquentPatronCount,
                totalCollectedToday,
                paymentsTodayCount,
                totalCollectedAllTime,
                waivedFineCount,
                lastScanJob
        );
    }

    @Transactional
    public int syncUnpaidPatronSnapshot(Long patronId, String patronName, String patronEmail) {
        return fineRepository.updatePatronSnapshotByPatronIdAndStatus(
                patronId,
                FineStatus.UNPAID,
                patronName.trim(),
                patronEmail.trim().toLowerCase()
        );
    }

    /**
     * Mandatory IDOR protection (BACKEND_ALIGNMENT.md Section 2.3):
     * A READER can only access their own patronId.
     */
    private void enforcePatronOwnership(Long targetPatronId, Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            if (principal.isReader() && !principal.id().equals(targetPatronId)) {
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "FORBIDDEN",
                        "Readers can only access their own fine records"
                );
            }
        }
    }

    private String extractActor(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal.username();
        }
        return authentication != null ? authentication.getName() : "system";
    }

    private record CommittedSettlement(
            SettleReturnResponse response,
            boolean lockCardAfterCommit,
            String cardNumber
    ) {
    }

    private record CommittedWaive(
            FineResponse fineResponse,
            String cardNumber,
            long remainingUnpaid
    ) {
    }

    private record CommittedRevert(
            Long loanId,
            Long fineId,
            String outcome,
            boolean unlockCardAfterCommit,
            String cardNumber
    ) {
    }
}
