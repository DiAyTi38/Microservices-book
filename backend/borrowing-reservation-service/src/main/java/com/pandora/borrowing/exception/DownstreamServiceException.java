package com.pandora.borrowing.exception;

import lombok.Getter;

@Getter
public class DownstreamServiceException extends RuntimeException {

    private final String serviceName;
    private final int httpStatus;
    private final String errorCode;

    public DownstreamServiceException(String serviceName, int httpStatus, String errorCode, String message) {
        super(message);
        this.serviceName = serviceName;
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }
}
