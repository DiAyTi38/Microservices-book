package com.pandora.catalog.dto.request;

import com.pandora.catalog.domain.enums.CopyStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateCopyStatusRequest(
        CopyStatus expectedCurrentStatus,

        @NotNull(message = "newStatus is required")
        CopyStatus newStatus
) {
}
