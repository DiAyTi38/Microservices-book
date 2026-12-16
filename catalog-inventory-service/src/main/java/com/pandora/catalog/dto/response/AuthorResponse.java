package com.pandora.catalog.dto.response;

import java.time.OffsetDateTime;

public record AuthorResponse(
        Long id,
        String name,
        String nationality,
        String biography,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
