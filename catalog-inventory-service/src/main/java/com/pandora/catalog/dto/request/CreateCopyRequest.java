package com.pandora.catalog.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCopyRequest(
        @NotBlank(message = "Copy barcode is required")
        @Size(max = 32, message = "Barcode must not exceed 32 characters")
        String barcode,

        @Size(max = 100, message = "Shelf location must not exceed 100 characters")
        String shelfLocation,

        @Size(max = 255, message = "Condition note must not exceed 255 characters")
        String conditionNote
) {
}
