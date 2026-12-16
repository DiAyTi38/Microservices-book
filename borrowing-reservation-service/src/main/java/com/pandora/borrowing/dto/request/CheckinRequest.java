package com.pandora.borrowing.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CheckinRequest(
        @NotBlank(message = "copyBarcode is required")
        @Size(max = 32, message = "copyBarcode must not exceed 32 characters")
        String copyBarcode
) {
}
