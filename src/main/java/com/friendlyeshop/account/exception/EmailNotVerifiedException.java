package com.friendlyeshop.account.exception;

public class EmailNotVerifiedException extends RuntimeException {
    public static final String MESSAGE = "Debés verificar tu email antes de iniciar sesión.";

    public EmailNotVerifiedException() {
        super(MESSAGE);
    }
}
