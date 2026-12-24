package com.pandora.identity.service;

import com.pandora.identity.config.TimeConfig;
import com.pandora.identity.domain.CardStatus;
import com.pandora.identity.domain.User;
import com.pandora.identity.dto.PagedResponse;
import com.pandora.identity.dto.PatronStatsResponse;
import com.pandora.identity.dto.PatronSummaryResponse;
import com.pandora.identity.dto.UpdateMyProfileRequest;
import com.pandora.identity.exception.DuplicateResourceException;
import com.pandora.identity.exception.ResourceNotFoundException;
import com.pandora.identity.repository.CardValidationProjection;
import com.pandora.identity.repository.MemberCardRepository;
import com.pandora.identity.repository.PatronDirectoryProjection;
import com.pandora.identity.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@Service
public class PatronService {

    private final MemberCardRepository memberCardRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final PatronSnapshotSyncClient patronSnapshotSyncClient;

    @Autowired
    public PatronService(MemberCardRepository memberCardRepository,
                         UserRepository userRepository,
                         Clock clock,
                         PatronSnapshotSyncClient patronSnapshotSyncClient) {
        this.memberCardRepository = memberCardRepository;
        this.userRepository = userRepository;
        this.clock = clock != null ? clock : Clock.system(TimeConfig.VN_ZONE);
        this.patronSnapshotSyncClient = patronSnapshotSyncClient;
    }

    public PatronService(MemberCardRepository memberCardRepository,
                         UserRepository userRepository,
                         Clock clock) {
        this(memberCardRepository, userRepository, clock, null);
    }

    public PatronService(MemberCardRepository memberCardRepository, UserRepository userRepository) {
        this(memberCardRepository, userRepository, Clock.system(TimeConfig.VN_ZONE), null);
    }

    @Transactional(readOnly = true)
    public PagedResponse<PatronSummaryResponse> getPatrons(CardStatus status,
                                                           String keyword,
                                                           int page,
                                                           int size) {
        String safeKeyword = keyword != null ? keyword.trim() : "";
        String filterMode = status != null ? status.name() : "ALL";
        LocalDate currentDate = today();

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "id")
        );

        Page<PatronDirectoryProjection> resultPage =
                userRepository.searchPatronDirectory(safeKeyword, filterMode, currentDate, pageable);

        List<PatronSummaryResponse> items = resultPage.getContent().stream()
                .map(row -> toSummary(row, currentDate))
                .toList();

        return new PagedResponse<>(
                items,
                resultPage.getNumber(),
                resultPage.getSize(),
                resultPage.getTotalElements(),
                resultPage.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public PatronSummaryResponse getPatronById(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND",
                        "Patron not found with id: " + userId));

        return buildPatronSummary(user);
    }

    @Transactional
    public PatronSummaryResponse updateMyProfile(Long userId, UpdateMyProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND",
                        "Patron not found with id: " + userId));

        String normalizedFullName = request.fullName().trim();
        String normalizedEmail = request.email().trim().toLowerCase();
        String normalizedPhone = normalizePhone(request.phone());

        if (userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, userId)) {
            throw new DuplicateResourceException("EMAIL_EXISTS", "Email is already registered");
        }

        boolean snapshotChanged = !Objects.equals(user.getFullName(), normalizedFullName)
                || !Objects.equals(user.getEmail(), normalizedEmail);

        user.setFullName(normalizedFullName);
        user.setEmail(normalizedEmail);
        user.setPhone(normalizedPhone);

        User saved = userRepository.save(user);

        if (snapshotChanged && patronSnapshotSyncClient != null) {
            scheduleSnapshotSync(saved.getId(), saved.getFullName(), saved.getEmail());
        }

        return buildPatronSummary(saved);
    }

    private PatronSummaryResponse buildPatronSummary(User user) {
        CardValidationProjection card = memberCardRepository.findValidationProjectionByUserId(user.getId())
                .orElse(null);

        LocalDate currentDate = today();
        CardStatus effectiveStatus = card != null
                ? resolveEffectiveStatus(card.getStatus(), card.getExpiryDate(), currentDate)
                : null;
        String effectiveLockReason = card != null
                ? resolveEffectiveLockReason(effectiveStatus, card.getLockReason())
                : null;

        return new PatronSummaryResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                card != null ? card.getCardNumber() : null,
                effectiveStatus,
                card != null ? card.getIssuedDate() : null,
                card != null ? card.getExpiryDate() : null,
                effectiveLockReason
        );
    }

    private void scheduleSnapshotSync(Long patronId, String fullName, String email) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    patronSnapshotSyncClient.syncBestEffort(patronId, fullName, email);
                }
            });
        } else {
            patronSnapshotSyncClient.syncBestEffort(patronId, fullName, email);
        }
    }

    private String normalizePhone(String phone) {
        if (phone == null) {
            return null;
        }
        String trimmed = phone.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Transactional(readOnly = true)
    public PatronStatsResponse getPatronStats() {
        LocalDate currentDate = today();
        long totalPatrons = userRepository.countAllPatrons();
        long active = memberCardRepository.countEffectiveActiveCards(currentDate);
        long locked = memberCardRepository.countByStatus(CardStatus.LOCKED);
        long expired = memberCardRepository.countEffectiveExpiredCards(currentDate);
        return new PatronStatsResponse(totalPatrons, active, locked, expired);
    }

    private PatronSummaryResponse toSummary(PatronDirectoryProjection row, LocalDate currentDate) {
        CardStatus effectiveStatus = resolveEffectiveStatus(row.getCardStatus(), row.getExpiryDate(), currentDate);
        String effectiveLockReason = resolveEffectiveLockReason(effectiveStatus, row.getLockReason());

        return new PatronSummaryResponse(
                row.getPatronId(),
                row.getUsername(),
                row.getFullName(),
                row.getEmail(),
                row.getPhone(),
                row.getCardNumber(),
                effectiveStatus,
                row.getIssuedDate(),
                row.getExpiryDate(),
                effectiveLockReason
        );
    }

    private CardStatus resolveEffectiveStatus(CardStatus rawStatus, LocalDate expiryDate, LocalDate currentDate) {
        if (rawStatus == null) {
            return null;
        }
        if (rawStatus == CardStatus.ACTIVE && expiryDate != null && expiryDate.isBefore(currentDate)) {
            return CardStatus.EXPIRED;
        }
        return rawStatus;
    }

    private String resolveEffectiveLockReason(CardStatus effectiveStatus, String rawLockReason) {
        if (effectiveStatus == CardStatus.EXPIRED && (rawLockReason == null || rawLockReason.isBlank())) {
            return "CARD_EXPIRED";
        }
        return rawLockReason;
    }

    private LocalDate today() {
        return LocalDate.now(clock != null ? clock : Clock.system(TimeConfig.VN_ZONE));
    }
}
