package com.pandora.catalog.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateBookRequest(
        @NotBlank(message = "ISBN is required")
        @Size(max = 20, message = "ISBN must not exceed 20 characters")
        String isbn,

        @NotBlank(message = "Title is required")
        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,

        @Size(max = 255, message = "Subtitle must not exceed 255 characters")
        String subtitle,

        @NotNull(message = "authorId is required")
        Long authorId,

        @NotNull(message = "categoryId is required")
        Long categoryId,

        @Size(max = 150, message = "Publisher must not exceed 150 characters")
        String publisher,

        @Min(value = 1000, message = "Published year must be >= 1000")
        @Max(value = 2100, message = "Published year must be <= 2100")
        Integer publishedYear,

        @NotBlank(message = "DDC code is required")
        @Size(max = 30, message = "DDC code must not exceed 30 characters")
        String ddcCode,

        @NotBlank(message = "Shelf location is required")
        @Size(max = 100, message = "Shelf location must not exceed 100 characters")
        String shelfLocation,

        @Size(max = 4000, message = "Description must not exceed 4000 characters")
        String description,

        @Size(max = 500, message = "Cover image URL must not exceed 500 characters")
        String coverImageUrl,

        Boolean featured,

        @Min(value = 0, message = "Initial copy count cannot be negative")
        @Max(value = 50, message = "Cannot generate more than 50 initial copies at once")
        Integer initialCopies
) {
}
