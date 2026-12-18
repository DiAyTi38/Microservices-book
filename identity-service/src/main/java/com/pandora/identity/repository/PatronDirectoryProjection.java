package com.pandora.identity.repository;

import com.pandora.identity.domain.CardStatus;

import java.time.LocalDate;

public interface PatronDirectoryProjection {
    Long getPatronId();
    String getUsername();
    String getFullName();
    String getEmail();
    String getPhone();
    String getCardNumber();
    CardStatus getCardStatus();
    LocalDate getIssuedDate();
    LocalDate getExpiryDate();
    String getLockReason();
}
