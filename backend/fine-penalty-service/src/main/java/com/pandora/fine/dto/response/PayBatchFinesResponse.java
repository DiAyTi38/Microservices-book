package com.pandora.fine.dto.response;

import com.pandora.fine.enums.PaymentMethod;

import java.time.OffsetDateTime;
import java.util.List;

public record PayBatchFinesResponse(
        Long transactionId,
        List<Long> fineIds,
        List<Long> loanIds,
        Long patronId,
        String cardNumber,
        Long totalAmountPaid,
        int paidCount,
        PaymentMethod paymentMethod,
        String referenceCode,
        String cashierUsername,
        OffsetDateTime paidAt,
        long remainingUnpaidCount,
        boolean cardUnlocked,
        String unlockNote
) {
}
