package com.friendlyeshop.account.exception;

public class InvalidAddressRequestException extends RuntimeException {
    public InvalidAddressRequestException(String message) {
        super(message);
    }
}
