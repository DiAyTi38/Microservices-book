package com.pandora.fine.dto.response;

import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.PaymentMethod;

import java.time.OffsetDateTime;

public record PayFineResponse(
        Long transactionId,
        Long fineId,
        Long loanId,
        Long patronId,
        String cardNumber,
        Long amountPaid,
        PaymentMethod paymentMethod,
        String referenceCode,
        String cashierUsername,
        OffsetDateTime paidAt,
        FineStatus fineStatus,
        long remainingUnpaidCount,
        boolean cardUnlocked,
        String unlockNote
) {
}
