package com.pandora.identity.domain;

import com.pandora.identity.config.TimeConfig;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "member_cards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MemberCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "card_number", nullable = false, unique = true, length = 30)
    private String cardNumber;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CardStatus status;

    @Column(name = "issued_date", nullable = false)
    private LocalDate issuedDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "lock_reason")
    private String lockReason;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "member_card_lock_reasons", joinColumns = @JoinColumn(name = "card_id"))
    @Column(name = "reason", nullable = false, length = 64)
    @Builder.Default
    private Set<String> lockReasons = new LinkedHashSet<>();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public void initializeLockReasonsIfNeeded() {
        if (this.lockReasons == null) {
            this.lockReasons = new LinkedHashSet<>();
        }
        if (this.lockReasons.isEmpty()
                && this.status == CardStatus.LOCKED
                && this.lockReason != null
                && !this.lockReason.isBlank()) {
            for (String token : this.lockReason.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) {
                    this.lockReasons.add(trimmed);
                }
            }
        }
    }

    public void syncLockReasonSummary() {
        if (this.lockReasons == null || this.lockReasons.isEmpty()) {
            this.lockReason = null;
        } else {
            this.lockReason = String.join(", ", this.lockReasons);
        }
    }

    @PrePersist
    @PreUpdate
    void touchUpdatedAt() {
        updatedAt = OffsetDateTime.now(TimeConfig.VN_ZONE);
    }
}
