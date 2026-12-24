package com.pandora.fine.dto.request;

import com.pandora.fine.enums.PaymentMethod;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record PayBatchFinesRequest(
        @NotEmpty(message = "fineIds must contain at least one fine ID")
        List<@NotNull Long> fineIds,
        @NotNull(message = "paymentMethod is required")
        PaymentMethod paymentMethod,
        String referenceCode
) {
}
