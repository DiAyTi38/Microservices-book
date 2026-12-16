package com.pandora.fine.exception;

import org.springframework.http.HttpStatus;

public class DownstreamServiceException extends ApiException {

    public DownstreamServiceException(String errorCode, String message, Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, errorCode, message, cause);
    }

    public DownstreamServiceException(String errorCode, String message) {
        super(HttpStatus.BAD_GATEWAY, errorCode, message);
    }
}
