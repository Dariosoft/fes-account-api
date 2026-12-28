package com.friendlyeshop.account.exception;

public class InvalidCredentialsException extends RuntimeException {
    public static final String MESSAGE = "El email o la contraseña no son correctos.";

    public InvalidCredentialsException() {
        super(MESSAGE);
    }
}
