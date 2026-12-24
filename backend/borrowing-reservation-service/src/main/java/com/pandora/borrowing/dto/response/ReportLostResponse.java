package com.pandora.borrowing.dto.response;

import com.pandora.borrowing.client.dto.SettleReturnResponse;
import com.pandora.borrowing.domain.enums.LoanEffectiveState;

public record ReportLostResponse(
        LoanResponse loan,
        long daysLate,
        LoanEffectiveState effectiveStateBeforeLost,
        long overdueFineAmount,
        long replacementFee,
        long totalFineAmount,
        boolean fineIncurred,
        SettleReturnResponse fineSettlement
) {
}
