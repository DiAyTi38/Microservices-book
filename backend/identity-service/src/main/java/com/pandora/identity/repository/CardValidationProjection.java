package com.pandora.identity.repository;

import com.pandora.identity.domain.CardStatus;

import java.time.LocalDate;

/**
 * Lightweight projection for sub-50ms card validation queries.
 */
public interface CardValidationProjection {
    String getCardNumber();
    CardStatus getStatus();
    LocalDate getIssuedDate();
    LocalDate getExpiryDate();
    String getLockReason();
    Long getPatronId();
    String getFullName();
    String getUsername();
    String getEmail();
}
