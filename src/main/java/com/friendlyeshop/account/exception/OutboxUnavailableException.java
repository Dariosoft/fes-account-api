package com.friendlyeshop.account.exception;

public class OutboxUnavailableException extends RuntimeException {
    public static final String MESSAGE = "No se pudo registrar la solicitud de correo. Intentá nuevamente.";

    public OutboxUnavailableException(Throwable cause) {
        super(MESSAGE, cause);
    }
}
