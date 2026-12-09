package com.pandora.identity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record IssueCardRequest(
        @NotNull(message = "userId is required")
        Long userId,

        @Min(value = 1, message = "validityMonths must be at least 1")
        Integer validityMonths
) {
}
