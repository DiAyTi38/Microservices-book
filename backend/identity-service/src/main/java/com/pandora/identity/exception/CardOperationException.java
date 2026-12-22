package com.pandora.identity.exception;

import org.springframework.http.HttpStatus;

public class CardOperationException extends BusinessException {

    public CardOperationException(HttpStatus status, String errorCode, String message) {
        super(status, errorCode, message);
    }
}
