package com.friendlyeshop.account.exception;

public class InvalidTokenException extends RuntimeException {
    public static final String MESSAGE = "El enlace no es válido o ya fue usado.";

    public InvalidTokenException() {
        super(MESSAGE);
    }
}
