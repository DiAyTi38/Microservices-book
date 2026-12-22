package com.pandora.fine.exception;

public class CardNotFoundException extends RuntimeException {

    public static final String ERROR_CODE = "CARD_NOT_FOUND";

    public CardNotFoundException(String message) {
        super(message);
    }

    public String getErrorCode() {
        return ERROR_CODE;
    }
}
