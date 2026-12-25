package com.pandora.identity.service;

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
import com.pandora.identity.repository.CardValidationProjection;
import com.pandora.identity.repository.MemberCardRepository;
import com.pandora.identity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CardServiceTest {

    @Mock
    private MemberCardRepository memberCardRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CardService cardService;

    @Test
    void issueCard_success_generatesPdrCardNumber() {
        User user = User.builder().id(2L).fullName("Nguyen Van A").email("a@pandora.local").build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(user));
        when(memberCardRepository.existsByUserId(2L)).thenReturn(false);
        when(memberCardRepository.existsByCardNumber(anyString())).thenReturn(false);
        when(memberCardRepository.save(any(MemberCard.class))).thenAnswer(inv -> {
            MemberCard card = inv.getArgument(0);
            card.setId(5L);
            return card;
        });

        CardResponse response = cardService.issueCard(new IssueCardRequest(2L, 12));

        assertEquals(5L, response.id());
        assertTrue(response.cardNumber().startsWith("PDR-"));
        assertEquals(CardStatus.ACTIVE, response.status());
        assertEquals(LocalDate.now().plusMonths(12), response.expiryDate());
    }

    @Test
    void issueCard_alreadyExists_throwsDuplicateResource() {
        User user = User.builder().id(2L).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(user));
        when(memberCardRepository.existsByUserId(2L)).thenReturn(true);

        assertThrows(DuplicateResourceException.class,
                () -> cardService.issueCard(new IssueCardRequest(2L, 12)));
    }

    @Test
    void validateCard_activeNotExpired_returnsValidTrue() {
        CardValidationProjection projection = projection(
                "PDR-2026-1001", CardStatus.ACTIVE, LocalDate.now().plusDays(30), null);
        when(memberCardRepository.findValidationProjectionByCardNumber("PDR-2026-1001"))
                .thenReturn(Optional.of(projection));

        CardValidationResponse response = cardService.validateCard("PDR-2026-1001");

        assertTrue(response.valid());
        assertEquals(CardStatus.ACTIVE, response.status());
        assertEquals(2L, response.patronId());
    }

    @Test
    void validateCard_locked_returnsValidFalseWithReason() {
        CardValidationProjection projection = projection(
                "PDR-2026-1001", CardStatus.LOCKED, LocalDate.now().plusDays(30), "OVERDUE_FINE");
        when(memberCardRepository.findValidationProjectionByCardNumber("PDR-2026-1001"))
                .thenReturn(Optional.of(projection));

        CardValidationResponse response = cardService.validateCard("PDR-2026-1001");

        assertFalse(response.valid());
        assertEquals(CardStatus.LOCKED, response.status());
        assertEquals("OVERDUE_FINE", response.lockReason());
    }

    @Test
    void validateCard_pastExpiryDate_returnsValidFalseAndExpired() {
        CardValidationProjection projection = projection(
                "PDR-2026-1001", CardStatus.ACTIVE, LocalDate.now().minusDays(1), null);
        when(memberCardRepository.findValidationProjectionByCardNumber("PDR-2026-1001"))
                .thenReturn(Optional.of(projection));

        CardValidationResponse response = cardService.validateCard("PDR-2026-1001");

        assertFalse(response.valid());
        assertEquals(CardStatus.EXPIRED, response.status());
        assertEquals("CARD_EXPIRED", response.lockReason());
    }

    @Test
    void updateCardStatus_lockAndUnlock_updatesStatusAndClearsReason() {
        User user = User.builder().id(2L).fullName("Nguyen Van A").email("a@pandora.local").build();
        MemberCard card = MemberCard.builder()
                .id(1L)
                .cardNumber("PDR-2026-1001")
                .user(user)
                .status(CardStatus.ACTIVE)
                .issuedDate(LocalDate.now().minusMonths(1))
                .expiryDate(LocalDate.now().plusMonths(11))
                .build();

        when(memberCardRepository.findByCardNumber("PDR-2026-1001")).thenReturn(Optional.of(card));
        when(memberCardRepository.save(any(MemberCard.class))).thenAnswer(inv -> inv.getArgument(0));

        CardResponse locked = cardService.updateCardStatus(
                "PDR-2026-1001", new UpdateCardStatusRequest(CardStatus.LOCKED, "OVERDUE_FINE"));
        assertEquals(CardStatus.LOCKED, locked.status());
        assertEquals("OVERDUE_FINE", locked.lockReason());

        CardResponse unlocked = cardService.updateCardStatus(
                "PDR-2026-1001", new UpdateCardStatusRequest(CardStatus.ACTIVE, null));
        assertEquals(CardStatus.ACTIVE, unlocked.status());
        assertNull(unlocked.lockReason());
    }

    @Test
    void updateCardStatus_activateExpiredCard_throwsException() {
        User user = User.builder().id(2L).build();
        MemberCard card = MemberCard.builder()
                .id(1L)
                .cardNumber("PDR-2026-1001")
                .user(user)
                .status(CardStatus.EXPIRED)
                .issuedDate(LocalDate.now().minusYears(2))
                .expiryDate(LocalDate.now().minusDays(2))
                .build();
        when(memberCardRepository.findByCardNumber("PDR-2026-1001")).thenReturn(Optional.of(card));

        assertThrows(CardOperationException.class, () ->
                cardService.updateCardStatus("PDR-2026-1001", new UpdateCardStatusRequest(CardStatus.ACTIVE, null)));
    }

    @Test
    void updateCardStatus_internalUnlockDoesNotOverrideManualLibrarianLock_H2() {
        User user = User.builder().id(2L).fullName("Nguyen Van A").email("a@pandora.local").build();
        MemberCard card = MemberCard.builder()
                .id(1L)
                .cardNumber("PDR-2026-1001")
                .user(user)
                .status(CardStatus.ACTIVE)
                .issuedDate(LocalDate.now().minusMonths(1))
                .expiryDate(LocalDate.now().plusMonths(11))
                .build();
        when(memberCardRepository.findByCardNumber("PDR-2026-1001")).thenReturn(Optional.of(card));
        when(memberCardRepository.save(any(MemberCard.class))).thenAnswer(inv -> inv.getArgument(0));

        // Librarian locks manually
        cardService.updateCardStatus("PDR-2026-1001",
                new UpdateCardStatusRequest(CardStatus.LOCKED, "MANUAL_LIBRARIAN_LOCK"), false);
        // Nightly S4 job also locks for OVERDUE_FINE -> both reasons coexist
        CardResponse dualLocked = cardService.updateCardStatus("PDR-2026-1001",
                new UpdateCardStatusRequest(CardStatus.LOCKED, "OVERDUE_FINE"), true);
        assertEquals(CardStatus.LOCKED, dualLocked.status());
        assertTrue(dualLocked.lockReason().contains("MANUAL_LIBRARIAN_LOCK"));
        assertTrue(dualLocked.lockReason().contains("OVERDUE_FINE"));

        // S4 pays fine and requests ACTIVE -> removes ONLY OVERDUE_FINE; card remains LOCKED with MANUAL_LIBRARIAN_LOCK
        CardResponse afterFinePaid = cardService.updateCardStatus("PDR-2026-1001",
                new UpdateCardStatusRequest(CardStatus.ACTIVE, null), true);
        assertEquals(CardStatus.LOCKED, afterFinePaid.status());
        assertEquals("MANUAL_LIBRARIAN_LOCK", afterFinePaid.lockReason());

        // Librarian now lifts manual lock -> card finally becomes ACTIVE
        CardResponse afterManualUnlock = cardService.updateCardStatus("PDR-2026-1001",
                new UpdateCardStatusRequest(CardStatus.ACTIVE, null), false);
        assertEquals(CardStatus.ACTIVE, afterManualUnlock.status());
        assertNull(afterManualUnlock.lockReason());
    }

    @Test
    void updateCardStatus_librarianCannotManuallyUnlockFineLockedCard_H3() {
        User user = User.builder().id(2L).fullName("Nguyen Van A").email("a@pandora.local").build();
        MemberCard card = MemberCard.builder()
                .id(1L)
                .cardNumber("PDR-2026-1001")
                .user(user)
                .status(CardStatus.LOCKED)
                .lockReason("OVERDUE_FINE")
                .issuedDate(LocalDate.now().minusMonths(1))
                .expiryDate(LocalDate.now().plusMonths(11))
                .build();
        when(memberCardRepository.findByCardNumber("PDR-2026-1001")).thenReturn(Optional.of(card));

        CardOperationException ex = assertThrows(CardOperationException.class, () ->
                cardService.updateCardStatus("PDR-2026-1001",
                        new UpdateCardStatusRequest(CardStatus.ACTIVE, null), false));
        assertEquals("FINE_LOCK_CANNOT_MANUAL_UNLOCK", ex.getErrorCode());
    }

    @Test
    void renewCard_revivesExpiredCardAndBlocksFineLockedCard_H5() {
        User user = User.builder().id(2L).fullName("Nguyen Van A").email("a@pandora.local").build();
        MemberCard expiredCard = MemberCard.builder()
                .id(1L)
                .cardNumber("PDR-2025-1001")
                .user(user)
                .status(CardStatus.EXPIRED)
                .issuedDate(LocalDate.now().minusYears(1))
                .expiryDate(LocalDate.now().minusDays(10))
                .build();
        when(memberCardRepository.findByCardNumber("PDR-2025-1001")).thenReturn(Optional.of(expiredCard));
        when(memberCardRepository.save(any(MemberCard.class))).thenAnswer(inv -> inv.getArgument(0));

        CardResponse renewed = cardService.renewCard("PDR-2025-1001", new RenewCardRequest(12));
        assertEquals(CardStatus.ACTIVE, renewed.status());
        assertNull(renewed.lockReason());
        assertEquals(LocalDate.now().plusMonths(12), renewed.expiryDate());

        // Card with unpaid fine lock cannot be renewed
        MemberCard fineLocked = MemberCard.builder()
                .id(2L)
                .cardNumber("PDR-2025-1002")
                .user(user)
                .status(CardStatus.LOCKED)
                .lockReason("OVERDUE_FINE")
                .issuedDate(LocalDate.now().minusYears(1))
                .expiryDate(LocalDate.now().minusDays(2))
                .build();
        when(memberCardRepository.findByCardNumber("PDR-2025-1002")).thenReturn(Optional.of(fineLocked));

        CardOperationException ex = assertThrows(CardOperationException.class, () ->
                cardService.renewCard("PDR-2025-1002", new RenewCardRequest(12)));
        assertEquals("CARD_HAS_FINE_LOCK", ex.getErrorCode());
    }

    private CardValidationProjection projection(String cardNumber,
                                                    CardStatus status,
                                                    LocalDate expiryDate,
                                                    String lockReason) {
        return new CardValidationProjection() {
            @Override public String getCardNumber() { return cardNumber; }
            @Override public CardStatus getStatus() { return status; }
            @Override public LocalDate getIssuedDate() { return LocalDate.now().minusMonths(1); }
            @Override public LocalDate getExpiryDate() { return expiryDate; }
            @Override public String getLockReason() { return lockReason; }
            @Override public Long getPatronId() { return 2L; }
            @Override public String getFullName() { return "Nguyen Van A"; }
            @Override public String getUsername() { return "reader1"; }
            @Override public String getEmail() { return "a@pandora.local"; }
        };
    }
}
