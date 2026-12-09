package com.pandora.identity.service;

import com.pandora.identity.domain.CardStatus;
import com.pandora.identity.domain.MemberCard;
import com.pandora.identity.domain.User;
import com.pandora.identity.dto.PagedResponse;
import com.pandora.identity.dto.PatronStatsResponse;
import com.pandora.identity.dto.PatronSummaryResponse;
import com.pandora.identity.exception.ResourceNotFoundException;
import com.pandora.identity.repository.CardValidationProjection;
import com.pandora.identity.repository.MemberCardRepository;
import com.pandora.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PatronService {

    private final MemberCardRepository memberCardRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PagedResponse<PatronSummaryResponse> getPatrons(CardStatus status,
                                                           String keyword,
                                                           int page,
                                                           int size) {
        String safeKeyword = keyword != null ? keyword.trim() : "";
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "id")
        );

        Page<MemberCard> resultPage = status != null
                ? memberCardRepository.searchPatronsByStatus(status, safeKeyword, pageable)
                : memberCardRepository.searchPatrons(safeKeyword, pageable);

        List<PatronSummaryResponse> items = resultPage.getContent().stream()
                .map(this::toSummary)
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

        CardValidationProjection card = memberCardRepository.findValidationProjectionByUserId(userId)
                .orElse(null);

        return new PatronSummaryResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                card != null ? card.getCardNumber() : null,
                card != null ? card.getStatus() : null,
                card != null ? card.getIssuedDate() : null,
                card != null ? card.getExpiryDate() : null,
                card != null ? card.getLockReason() : null
        );
    }

    @Transactional(readOnly = true)
    public PatronStatsResponse getPatronStats() {
        long active = memberCardRepository.countByStatus(CardStatus.ACTIVE);
        long locked = memberCardRepository.countByStatus(CardStatus.LOCKED);
        long expired = memberCardRepository.countByStatus(CardStatus.EXPIRED);
        return new PatronStatsResponse(active + locked + expired, active, locked, expired);
    }

    private PatronSummaryResponse toSummary(MemberCard card) {
        User user = card.getUser();
        return new PatronSummaryResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                card.getCardNumber(),
                card.getStatus(),
                card.getIssuedDate(),
                card.getExpiryDate(),
                card.getLockReason()
        );
    }
}
