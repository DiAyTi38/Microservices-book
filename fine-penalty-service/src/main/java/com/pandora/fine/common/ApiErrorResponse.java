package com.pandora.fine.common;

import java.time.OffsetDateTime;
import java.util.Map;

public record ApiErrorResponse(
        OffsetDateTime timestamp,
        int status,
        String errorCode,
        String message,
        String path,
        Map<String, String> validationErrors
) {
    public static ApiErrorResponse of(int status, String errorCode, String message, String path) {
        return new ApiErrorResponse(TimeConstants.now(), status, errorCode, message, path, null);
    }

    public static ApiErrorResponse ofValidation(
            int status, String errorCode, String message, String path, Map<String, String> validationErrors) {
        return new ApiErrorResponse(TimeConstants.now(), status, errorCode, message, path, validationErrors);
    }
}
