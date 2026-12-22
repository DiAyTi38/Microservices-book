package com.pandora.borrowing.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CheckoutRequest(
        @NotBlank(message = "cardNumber is required")
        @Size(max = 32, message = "cardNumber must not exceed 32 characters")
        String cardNumber,

        @NotBlank(message = "copyBarcode is required")
        @Size(max = 32, message = "copyBarcode must not exceed 32 characters")
        String copyBarcode
) {
}
