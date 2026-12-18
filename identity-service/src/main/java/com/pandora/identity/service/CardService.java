package com.pandora.identity.service;

import com.pandora.identity.config.TimeConfig;
import com.pandora.identity.domain.CardStatus;
import com.pandora.identity.domain.MemberCard;
import com.pandora.identity.domain.User;
import com.pandora.identity.dto.CardResponse;
import com.pandora.identity.dto.CardValidationResponse;
import com.pandora.identity.dto.IssueCardRequest;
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

@Service
public class CardService {

    private static final int DEFAULT_VALIDITY_MONTHS = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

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
     * Idempotent status transition used by Librarians and fine-penalty-service (Lock/Unlock).
     */
    @Transactional
    public CardResponse updateCardStatus(String cardNumber, UpdateCardStatusRequest request) {
        MemberCard card = memberCardRepository.findByCardNumber(cardNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("CARD_NOT_FOUND",
                        "Member card not found: " + cardNumber));

        if (request.status() == CardStatus.LOCKED) {
            String reason = (request.lockReason() != null && !request.lockReason().isBlank())
                    ? request.lockReason().trim()
                    : "LOCKED_BY_SYSTEM";
            card.setStatus(CardStatus.LOCKED);
            card.setLockReason(reason);
        } else if (request.status() == CardStatus.ACTIVE) {
            if (card.getExpiryDate().isBefore(today())) {
                throw new CardOperationException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "CARD_EXPIRED_CANNOT_ACTIVATE",
                        "Cannot activate an expired card; renew expiry date first"
                );
            }
            card.setStatus(CardStatus.ACTIVE);
            card.setLockReason(null);
        } else if (request.status() == CardStatus.EXPIRED) {
            card.setStatus(CardStatus.EXPIRED);
            card.setLockReason(request.lockReason());
        }

        MemberCard saved = memberCardRepository.save(card);
        return toCardResponse(saved, saved.getUser());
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
