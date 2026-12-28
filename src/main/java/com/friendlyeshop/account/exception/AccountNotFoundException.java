package com.friendlyeshop.account.exception;

public class AccountNotFoundException extends RuntimeException {
    public static final String MESSAGE = "No existe una cuenta con ese email.";

    public AccountNotFoundException() {
        super(MESSAGE);
    }
}
