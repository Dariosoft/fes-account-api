package com.friendlyeshop.account.auth.password;

import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import org.springframework.stereotype.Component;

@Component
public class PasswordPolicy {
    static final int MIN_LENGTH = 8;

    static final int MAX_LENGTH = 128;

    static final String MESSAGE = "La contraseña debe tener entre 8 y 128 caracteres.";

    public void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < MIN_LENGTH || rawPassword.length() > MAX_LENGTH) {
            throw new InvalidAccountRequestException(MESSAGE);
        }
    }
}
