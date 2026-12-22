package com.pandora.identity.dto;

import com.pandora.identity.domain.CardStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateCardStatusRequest(
        @NotNull(message = "status is required")
        CardStatus status,

        @Size(max = 255, message = "lockReason must not exceed 255 characters")
        String lockReason
) {
}
