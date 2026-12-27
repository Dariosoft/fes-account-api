package com.friendlyeshop.account.exception;

public class ExpiredTokenException extends RuntimeException {
    public static final String MESSAGE = "El enlace expiró. Solicitá uno nuevo.";

    public ExpiredTokenException() {
        super(MESSAGE);
    }
}
