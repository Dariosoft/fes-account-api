package com.friendlyeshop.account.exception;

public class AddressNotFoundException extends RuntimeException {
    public static final String ERROR_CODE = "ADDRESS_NOT_FOUND";

    public static final String MESSAGE = "La dirección no existe.";

    public AddressNotFoundException() {
        super(MESSAGE);
    }
}
