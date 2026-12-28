package com.friendlyeshop.account.exception;

public class EmailAlreadyExistsException extends RuntimeException {
    public static final String MESSAGE = "Ya existe una cuenta con ese email.";

    public EmailAlreadyExistsException() {
        super(MESSAGE);
    }
}
