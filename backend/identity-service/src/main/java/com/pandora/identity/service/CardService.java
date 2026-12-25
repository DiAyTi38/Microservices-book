package com.pandora.identity.service;

import com.pandora.identity.config.TimeConfig;
import com.pandora.identity.domain.CardStatus;
import com.pandora.identity.domain.MemberCard;
import com.pandora.identity.domain.User;
import com.pandora.identity.dto.CardResponse;
import com.pandora.identity.dto.CardValidationResponse;
import com.pandora.identity.dto.IssueCardRequest;
import com.pandora.identity.dto.RenewCardRequest;
import com.pandora.identity.dto.UpdateCardStatusRequest;
import com.pandora.identity.exception.CardOperationException;
import com.pandora.identity.exception.DuplicateResourceException;
import com.pandora.identity.exception.ResourceNotFoundException;
import com.pandora.identity.repository.CardValidationProjection;
import com.pandora.identity.repository.MemberCardRepository;
import com.pandora.identity.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;

@Service
public class CardService {

    private static final int DEFAULT_VALIDITY_MONTHS = 12;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> FINE_LOCK_REASONS = Set.of("OVERDUE_FINE", "LOST_BOOK_FINE");
    private static final String DEFAULT_INTERNAL_LOCK_REASON = "OVERDUE_FINE";
    private static final String DEFAULT_MANUAL_LOCK_REASON = "MANUAL_LIBRARIAN_LOCK";

    private final MemberCardRepository memberCardRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    @Autowired
    public CardService(MemberCardRepository memberCardRepository,
                       UserRepository userRepository,
                       Clock clock) {
        this.memberCardRepository = memberCardRepository;
        this.userRepository = userRepository;
        this.clock = clock != null ? clock : Clock.system(TimeConfig.VN_ZONE);
    }

    public CardService(MemberCardRepository memberCardRepository, UserRepository userRepository) {
        this(memberCardRepository, userRepository, Clock.system(TimeConfig.VN_ZONE));
    }

    @Transactional
    public CardResponse issueCard(IssueCardRequest request) {
        User user = userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND",
                        "User not found with id: " + request.userId()));

        if (memberCardRepository.existsByUserId(user.getId())) {
            throw new DuplicateResourceException("CARD_ALREADY_ISSUED",
                    "Patron already has a member card");
        }

        int months = request.validityMonths() != null ? request.validityMonths() : DEFAULT_VALIDITY_MONTHS;
        LocalDate issuedDate = today();
        LocalDate expiryDate = issuedDate.plusMonths(months);

        MemberCard card = MemberCard.builder()
                .cardNumber(generateUniqueCardNumber(issuedDate.getYear()))
                .user(user)
                .status(CardStatus.ACTIVE)
                .issuedDate(issuedDate)
                .expiryDate(expiryDate)
                .build();

        try {
            MemberCard saved = memberCardRepository.save(card);
            return toCardResponse(saved, user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("CARD_ALREADY_ISSUED",
                    "Patron already has a member card");
        }
    }

    /**
     * Sub-50ms card validation endpoint consumed by borrowing-reservation-service.
     */
    @Transactional(readOnly = true)
    public CardValidationResponse validateCard(String cardNumber) {
        CardValidationProjection card = memberCardRepository.findValidationProjectionByCardNumber(cardNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("CARD_NOT_FOUND",
                        "Member card not found: " + cardNumber));

        LocalDate currentDate = today();
        boolean expiredByDate = card.getExpiryDate().isBefore(currentDate);
        CardStatus effectiveStatus = (card.getStatus() == CardStatus.ACTIVE && expiredByDate)
                ? CardStatus.EXPIRED
                : card.getStatus();
        boolean valid = effectiveStatus == CardStatus.ACTIVE;

        String effectiveReason = card.getLockReason();
        if (!valid && (effectiveReason == null || effectiveReason.isBlank()) && effectiveStatus == CardStatus.EXPIRED) {
            effectiveReason = "CARD_EXPIRED";
        }

        return new CardValidationResponse(
                valid,
                card.getCardNumber(),
                card.getPatronId(),
                card.getFullName(),
                card.getUsername(),
                card.getEmail(),
                effectiveStatus,
                card.getIssuedDate(),
                card.getExpiryDate(),
                effectiveReason
        );
    }

    /**
     * Backwards-compatible overload defaulting to INTERNAL caller privileges (used by internal tests).
     */
    @Transactional
    public CardResponse updateCardStatus(String cardNumber, UpdateCardStatusRequest request) {
        return updateCardStatus(cardNumber, request, true);
    }

    /**
     * Role-aware card lock/unlock lifecycle (H2 & H3):
     * - Locking ADDS the reason into member_card_lock_reasons without overwriting other lock reasons.
     * - Unlocking by ROLE_INTERNAL (S4 after fine payment/waive) removes ONLY fine lock reasons
     *   (OVERDUE_FINE, LOST_BOOK_FINE); the card becomes ACTIVE only when no lock reasons remain.
     * - Manual unlock by LIBRARIAN/ADMIN cannot bypass active fine locks; if both manual & fine locks exist,
     *   only manual locks are removed while fine locks remain until settled at the Cashier Desk.
     */
    @Transactional
    public CardResponse updateCardStatus(String cardNumber,
                                         UpdateCardStatusRequest request,
                                         boolean isInternalCaller) {
        MemberCard card = memberCardRepository.findByCardNumber(cardNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("CARD_NOT_FOUND",
                        "Member card not found: " + cardNumber));

        card.initializeLockReasonsIfNeeded();

        if (request.status() == CardStatus.LOCKED) {
            String fallback = isInternalCaller ? DEFAULT_INTERNAL_LOCK_REASON : DEFAULT_MANUAL_LOCK_REASON;
            String reason = (request.lockReason() != null && !request.lockReason().isBlank())
                    ? request.lockReason().trim()
                    : fallback;
            card.getLockReasons().add(reason);
            card.setStatus(CardStatus.LOCKED);
            card.syncLockReasonSummary();
        } else if (request.status() == CardStatus.ACTIVE) {
            if (card.getExpiryDate().isBefore(today())) {
                throw new CardOperationException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "CARD_EXPIRED_CANNOT_ACTIVATE",
                        "Cannot activate an expired card; renew expiry date first"
                );
            }

            if (isInternalCaller) {
                card.getLockReasons().removeIf(FINE_LOCK_REASONS::contains);
                if (card.getLockReasons().isEmpty()) {
                    card.setStatus(CardStatus.ACTIVE);
                    card.setLockReason(null);
                } else {
                    card.setStatus(CardStatus.LOCKED);
                    card.syncLockReasonSummary();
                }
            } else {
                boolean hasFineLock = hasFineLock(card);
                boolean hasManualLock = hasNonFineLock(card);
                if (hasFineLock && !hasManualLock) {
                    throw new CardOperationException(
                            HttpStatus.UNPROCESSABLE_ENTITY,
                            "FINE_LOCK_CANNOT_MANUAL_UNLOCK",
                            "Cannot manually unlock a card locked for unpaid fines; settle or waive fines at the Cashier Desk first"
                    );
                }
                if (hasFineLock) {
                    card.getLockReasons().removeIf(reason -> !FINE_LOCK_REASONS.contains(reason));
                    card.setStatus(CardStatus.LOCKED);
                    card.syncLockReasonSummary();
                } else {
                    card.getLockReasons().clear();
                    card.setStatus(CardStatus.ACTIVE);
                    card.setLockReason(null);
                }
            }
        } else if (request.status() == CardStatus.EXPIRED) {
            card.setStatus(CardStatus.EXPIRED);
            if (request.lockReason() != null && !request.lockReason().isBlank()) {
                card.setLockReason(request.lockReason().trim());
            } else {
                card.syncLockReasonSummary();
            }
        }

        MemberCard saved = memberCardRepository.save(card);
        return toCardResponse(saved, saved.getUser());
    }

    /**
     * Renews a member card's expiry date by N months (H5).
     * Blocked while unpaid fine lock reasons (OVERDUE_FINE / LOST_BOOK_FINE) remain on the card.
     * Revives an EXPIRED card to ACTIVE when no lock reasons remain.
     */
    @Transactional
    public CardResponse renewCard(String cardNumber, RenewCardRequest request) {
        MemberCard card = memberCardRepository.findByCardNumber(cardNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("CARD_NOT_FOUND",
                        "Member card not found: " + cardNumber));

        card.initializeLockReasonsIfNeeded();

        if (hasFineLock(card)) {
            throw new CardOperationException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "CARD_HAS_FINE_LOCK",
                    "Cannot renew member card while unpaid fine locks remain; settle or waive fines first"
            );
        }

        int months = request != null ? request.resolvedValidityMonths() : DEFAULT_VALIDITY_MONTHS;
        LocalDate currentDate = today();
        LocalDate baseDate = card.getExpiryDate().isAfter(currentDate) ? card.getExpiryDate() : currentDate;
        card.setExpiryDate(baseDate.plusMonths(months));

        if (card.getLockReasons().isEmpty()) {
            card.setStatus(CardStatus.ACTIVE);
            card.setLockReason(null);
        } else {
            card.setStatus(CardStatus.LOCKED);
            card.syncLockReasonSummary();
        }

        MemberCard saved = memberCardRepository.save(card);
        return toCardResponse(saved, saved.getUser());
    }

    private boolean hasFineLock(MemberCard card) {
        return card.getLockReasons().stream().anyMatch(FINE_LOCK_REASONS::contains);
    }

    private boolean hasNonFineLock(MemberCard card) {
        return card.getLockReasons().stream().anyMatch(reason -> !FINE_LOCK_REASONS.contains(reason));
    }

    private LocalDate today() {
        return LocalDate.now(clock != null ? clock : Clock.system(TimeConfig.VN_ZONE));
    }

    private String generateUniqueCardNumber(int year) {
        for (int attempt = 0; attempt < 20; attempt++) {
            int suffix = 1000 + RANDOM.nextInt(9000);
            String candidate = String.format("PDR-%d-%04d", year, suffix);
            if (!memberCardRepository.existsByCardNumber(candidate)) {
                return candidate;
            }
        }
        throw new CardOperationException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "CARD_NUMBER_GENERATION_FAILED",
                "Unable to allocate unique card number"
        );
    }

    private CardResponse toCardResponse(MemberCard card, User user) {
        return new CardResponse(
                card.getId(),
                card.getCardNumber(),
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                card.getStatus(),
                card.getIssuedDate(),
                card.getExpiryDate(),
                card.getLockReason(),
                card.getUpdatedAt()
        );
    }
}
