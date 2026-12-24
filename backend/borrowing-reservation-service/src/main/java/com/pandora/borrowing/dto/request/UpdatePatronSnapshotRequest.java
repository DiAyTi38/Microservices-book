package com.pandora.borrowing.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdatePatronSnapshotRequest(
        @NotBlank(message = "patronName is required")
        @Size(max = 100, message = "patronName must not exceed 100 characters")
        String patronName,

        @NotBlank(message = "patronEmail is required")
        @Email(message = "patronEmail must be a valid email address")
        @Size(max = 100, message = "patronEmail must not exceed 100 characters")
        String patronEmail
) {
}
