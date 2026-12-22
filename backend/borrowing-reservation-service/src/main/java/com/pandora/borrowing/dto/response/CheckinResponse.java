package com.pandora.borrowing.dto.response;

import com.pandora.borrowing.client.dto.SettleReturnResponse;
import com.pandora.borrowing.domain.enums.LoanEffectiveState;

public record CheckinResponse(
        LoanResponse loan,
        long daysLate,
        LoanEffectiveState effectiveStateBeforeReturn,
        boolean fineIncurred,
        SettleReturnResponse fineSettlement
) {
}
