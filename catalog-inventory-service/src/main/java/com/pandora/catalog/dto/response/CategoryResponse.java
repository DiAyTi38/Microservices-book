package com.pandora.catalog.dto.response;

import java.time.OffsetDateTime;

public record CategoryResponse(
        Long id,
        String name,
        String slug,
        String ddcPrefix,
        String description,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
