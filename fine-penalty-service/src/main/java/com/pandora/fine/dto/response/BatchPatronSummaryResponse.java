package com.pandora.fine.dto.response;

import java.util.Map;

public record BatchPatronSummaryResponse(
        Map<Long, Long> summaries
) {
}
