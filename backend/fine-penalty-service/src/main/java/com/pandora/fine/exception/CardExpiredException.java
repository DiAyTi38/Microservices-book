package com.pandora.fine.exception;

import org.springframework.http.HttpStatus;

public class CardExpiredException extends ApiException {

    public static final String ERROR_CODE = "CARD_EXPIRED_CANNOT_ACTIVATE";

    public CardExpiredException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, ERROR_CODE, message);
    }
}
