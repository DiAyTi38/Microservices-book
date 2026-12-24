package com.pandora.fine.dto.response;

import com.pandora.fine.entity.Fine;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.FineType;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record FineResponse(
        Long id,
        Long loanId,
        Long patronId,
        String cardNumber,
        String patronName,
        String patronEmail,
        String bookTitle,
        String copyBarcode,
        LocalDate dueDate,
        LocalDate returnedDate,
        Integer daysLate,
        Long dailyRate,
        Long replacementFee,
        Long amount,
        FineType fineType,
        FineStatus status,
        OffsetDateTime lastCalculatedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static FineResponse from(Fine fine) {
        return new FineResponse(
                fine.getId(),
                fine.getLoanId(),
                fine.getPatronId(),
                fine.getCardNumber(),
                fine.getPatronName(),
                fine.getPatronEmail(),
                fine.getBookTitle(),
                fine.getCopyBarcode(),
                fine.getDueDate(),
                fine.getReturnedDate(),
                fine.getDaysLate(),
                fine.getDailyRate(),
                fine.getReplacementFee() != null ? fine.getReplacementFee() : 0L,
                fine.getAmount(),
                fine.getFineType() != null ? fine.getFineType() : FineType.OVERDUE,
                fine.getStatus(),
                fine.getLastCalculatedAt(),
                fine.getCreatedAt(),
                fine.getUpdatedAt()
        );
    }
}
