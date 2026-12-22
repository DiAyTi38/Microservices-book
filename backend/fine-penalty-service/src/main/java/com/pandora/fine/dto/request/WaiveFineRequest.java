package com.pandora.fine.dto.request;

import jakarta.validation.constraints.NotBlank;

public record WaiveFineRequest(
        @NotBlank String reason
) {
}
