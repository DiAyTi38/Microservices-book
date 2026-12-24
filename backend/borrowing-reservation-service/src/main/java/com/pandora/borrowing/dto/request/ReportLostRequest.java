package com.pandora.borrowing.dto.request;

import com.pandora.borrowing.service.BorrowingConstants;
import jakarta.validation.constraints.Min;

public record ReportLostRequest(
        @Min(value = 0, message = "replacementFee must be 0 or greater")
        Long replacementFee
) {
    public long resolvedReplacementFee() {
        return replacementFee != null ? replacementFee : BorrowingConstants.DEFAULT_LOST_BOOK_REPLACEMENT_FEE;
    }
}
