package com.pandora.fine.dto.request;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BatchPatronSummaryRequest(
        @NotEmpty List<Long> patronIds
) {
}
