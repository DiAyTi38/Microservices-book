package com.pandora.fine.dto.request;

import com.pandora.fine.enums.PaymentMethod;
import jakarta.validation.constraints.NotNull;

public record PayFineRequest(
        @NotNull PaymentMethod paymentMethod,
        String referenceCode
) {
}
