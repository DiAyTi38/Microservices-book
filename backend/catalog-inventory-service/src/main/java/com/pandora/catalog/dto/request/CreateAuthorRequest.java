package com.pandora.catalog.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateAuthorRequest(
        @NotBlank(message = "Author name is required")
        @Size(max = 150, message = "Author name must not exceed 150 characters")
        String name,

        @Size(max = 100, message = "Nationality must not exceed 100 characters")
        String nationality,

        @Size(max = 4000, message = "Biography must not exceed 4000 characters")
        String biography
) {
}
