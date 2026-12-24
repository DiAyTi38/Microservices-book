package com.pandora.fine.entity;

import com.pandora.fine.common.TimeConstants;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.FineType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "fines")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Fine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id", nullable = false, unique = true)
    private Long loanId;

    @Column(name = "patron_id", nullable = false)
    private Long patronId;

    @Column(name = "card_number", nullable = false, length = 50)
    private String cardNumber;

    @Column(name = "patron_name", nullable = false, length = 150)
    private String patronName;

    @Column(name = "patron_email", length = 150)
    private String patronEmail;

    @Column(name = "book_title", nullable = false, length = 255)
    private String bookTitle;

    @Column(name = "copy_barcode", nullable = false, length = 50)
    private String copyBarcode;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "returned_date")
    private LocalDate returnedDate;

    @Column(name = "days_late", nullable = false)
    private Integer daysLate;

    @Column(name = "daily_rate", nullable = false)
    private Long dailyRate;

    @Column(name = "replacement_fee", nullable = false)
    private Long replacementFee;

    @Column(name = "amount", nullable = false)
    private Long amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "fine_type", nullable = false, length = 20)
    private FineType fineType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private FineStatus status;

    @Column(name = "last_calculated_at", nullable = false)
    private OffsetDateTime lastCalculatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    void onCreate() {
        OffsetDateTime now = TimeConstants.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.lastCalculatedAt == null) {
            this.lastCalculatedAt = now;
        }
        if (this.status == null) {
            this.status = FineStatus.UNPAID;
        }
        if (this.fineType == null) {
            this.fineType = FineType.OVERDUE;
        }
        if (this.dailyRate == null) {
            this.dailyRate = 5_000L;
        }
        if (this.replacementFee == null) {
            this.replacementFee = 0L;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = TimeConstants.now();
    }
}
