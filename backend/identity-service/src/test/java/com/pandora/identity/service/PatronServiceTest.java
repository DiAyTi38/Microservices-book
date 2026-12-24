package com.pandora.identity.service;

import com.pandora.identity.config.TimeConfig;
import com.pandora.identity.domain.CardStatus;
import com.pandora.identity.domain.User;
import com.pandora.identity.dto.PagedResponse;
import com.pandora.identity.dto.PatronStatsResponse;
import com.pandora.identity.dto.PatronSummaryResponse;
import com.pandora.identity.dto.UpdateMyProfileRequest;
import com.pandora.identity.exception.DuplicateResourceException;
import com.pandora.identity.repository.CardValidationProjection;
import com.pandora.identity.repository.MemberCardRepository;
import com.pandora.identity.repository.PatronDirectoryProjection;
import com.pandora.identity.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PatronServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-18T03:00:00Z"),
            TimeConfig.VN_ZONE
    );
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

    @Mock
    private MemberCardRepository memberCardRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PatronSnapshotSyncClient patronSnapshotSyncClient;

    private PatronService patronService;

    @BeforeEach
    void setUp() {
        patronService = new PatronService(memberCardRepository, userRepository, FIXED_CLOCK, patronSnapshotSyncClient);
    }

    @Test
    void getPatrons_includesNewlyRegisteredReaderWithoutCardAndResolvesExpiredCard() {
        PatronDirectoryProjection cardlessReader = directoryRow(
                6L, "newreader", "Tran Thi Moi", "new@pandora.local", "0909999999",
                null, null, null, null, null
        );
        PatronDirectoryProjection pastDueActiveCard = directoryRow(
                7L, "oldreader", "Le Van Cu", "old@pandora.local", "0908888888",
                "PDR-2025-1234", CardStatus.ACTIVE, TODAY.minusYears(1), TODAY.minusDays(1), null
        );

        when(userRepository.searchPatronDirectory(eq(""), eq("ALL"), eq(TODAY), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(cardlessReader, pastDueActiveCard)));

        PagedResponse<PatronSummaryResponse> result = patronService.getPatrons(null, null, 0, 20);

        assertEquals(2, result.items().size());

        PatronSummaryResponse first = result.items().get(0);
        assertEquals(6L, first.patronId());
        assertNull(first.cardNumber());
        assertNull(first.cardStatus());

        PatronSummaryResponse second = result.items().get(1);
        assertEquals(7L, second.patronId());
        assertEquals(CardStatus.EXPIRED, second.cardStatus());
        assertEquals("CARD_EXPIRED", second.lockReason());
    }

    @Test
    void getPatronById_computesEffectiveExpiredStatusByDate() {
        User user = User.builder()
                .id(7L)
                .username("oldreader")
                .fullName("Le Van Cu")
                .email("old@pandora.local")
                .build();
        CardValidationProjection card = new CardValidationProjection() {
            @Override public String getCardNumber() { return "PDR-2025-1234"; }
            @Override public CardStatus getStatus() { return CardStatus.ACTIVE; }
            @Override public LocalDate getIssuedDate() { return TODAY.minusYears(1); }
            @Override public LocalDate getExpiryDate() { return TODAY.minusDays(2); }
            @Override public String getLockReason() { return null; }
            @Override public Long getPatronId() { return 7L; }
            @Override public String getFullName() { return "Le Van Cu"; }
            @Override public String getUsername() { return "oldreader"; }
            @Override public String getEmail() { return "old@pandora.local"; }
        };

        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(memberCardRepository.findValidationProjectionByUserId(7L)).thenReturn(Optional.of(card));

        PatronSummaryResponse summary = patronService.getPatronById(7L);

        assertEquals(CardStatus.EXPIRED, summary.cardStatus());
        assertEquals("CARD_EXPIRED", summary.lockReason());
    }

    @Test
    void getPatronStats_usesEffectiveDateAwareCardCounts() {
        when(userRepository.countAllPatrons()).thenReturn(5L);
        when(memberCardRepository.countEffectiveActiveCards(TODAY)).thenReturn(3L);
        when(memberCardRepository.countByStatus(CardStatus.LOCKED)).thenReturn(1L);
        when(memberCardRepository.countEffectiveExpiredCards(TODAY)).thenReturn(0L);

        PatronStatsResponse stats = patronService.getPatronStats();

        assertEquals(5L, stats.totalPatrons());
        assertEquals(3L, stats.activeCards());
        assertEquals(1L, stats.lockedCards());
        assertEquals(0L, stats.expiredCards());
    }

    @Test
    void updateMyProfile_updatesFieldsNormalizesEmailAndSyncsSnapshots() {
        User existing = User.builder()
                .id(2L)
                .username("reader1")
                .fullName("Nguyen Minh Anh")
                .email("reader1@pandora.local")
                .phone("0901000001")
                .build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("reader1@gmail.com", 2L)).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(memberCardRepository.findValidationProjectionByUserId(2L)).thenReturn(Optional.empty());

        PatronSummaryResponse updated = patronService.updateMyProfile(
                2L,
                new UpdateMyProfileRequest("  Nguyen Minh Anh Updated ", " Reader1@Gmail.com ", " 0987654321 ")
        );

        assertEquals("Nguyen Minh Anh Updated", updated.fullName());
        assertEquals("reader1@gmail.com", updated.email());
        assertEquals("0987654321", updated.phone());
        verify(patronSnapshotSyncClient).syncBestEffort(2L, "Nguyen Minh Anh Updated", "reader1@gmail.com");
    }

    @Test
    void updateMyProfile_rejectsDuplicateEmailBelongingToAnotherUser() {
        User existing = User.builder()
                .id(2L)
                .username("reader1")
                .fullName("Nguyen Minh Anh")
                .email("reader1@pandora.local")
                .build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("taken@gmail.com", 2L)).thenReturn(true);

        DuplicateResourceException ex = assertThrows(
                DuplicateResourceException.class,
                () -> patronService.updateMyProfile(2L, new UpdateMyProfileRequest("Nguyen Minh Anh", "taken@gmail.com", null))
        );

        assertEquals("EMAIL_EXISTS", ex.getErrorCode());
        verify(userRepository, never()).save(any());
        verify(patronSnapshotSyncClient, never()).syncBestEffort(any(), any(), any());
    }

    private PatronDirectoryProjection directoryRow(
            Long patronId,
            String username,
            String fullName,
            String email,
            String phone,
            String cardNumber,
            CardStatus cardStatus,
            LocalDate issuedDate,
            LocalDate expiryDate,
            String lockReason
    ) {
        return new PatronDirectoryProjection() {
            @Override public Long getPatronId() { return patronId; }
            @Override public String getUsername() { return username; }
            @Override public String getFullName() { return fullName; }
            @Override public String getEmail() { return email; }
            @Override public String getPhone() { return phone; }
            @Override public String getCardNumber() { return cardNumber; }
            @Override public CardStatus getCardStatus() { return cardStatus; }
            @Override public LocalDate getIssuedDate() { return issuedDate; }
            @Override public LocalDate getExpiryDate() { return expiryDate; }
            @Override public String getLockReason() { return lockReason; }
        };
    }
}
