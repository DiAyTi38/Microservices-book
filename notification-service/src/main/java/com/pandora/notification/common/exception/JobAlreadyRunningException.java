package com.pandora.notification.common.exception;

public class JobAlreadyRunningException extends RuntimeException {

    private final String errorCode;

    public JobAlreadyRunningException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
