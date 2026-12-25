package com.pandora.identity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record RenewCardRequest(
        @Min(value = 1, message = "validityMonths must be at least 1")
        @Max(value = 60, message = "validityMonths must not exceed 60")
        Integer validityMonths
) {
    public int resolvedValidityMonths() {
        return validityMonths != null ? validityMonths : 12;
    }
}
