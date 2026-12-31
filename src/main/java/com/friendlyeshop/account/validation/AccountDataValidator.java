package com.friendlyeshop.account.validation;

import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import org.springframework.stereotype.Component;

@Component
public class AccountDataValidator {
    static final String FIRST_NAME_MESSAGE = "El nombre debe tener entre 1 y 80 caracteres.";

    static final String LAST_NAME_MESSAGE = "El apellido debe tener entre 1 y 80 caracteres.";

    private static final int NAME_MAX_LENGTH = 80;

    private final EmailNormalizer emailNormalizer;

    public AccountDataValidator(EmailNormalizer emailNormalizer) {
        this.emailNormalizer = emailNormalizer;
    }

    public AccountData validate(String rawEmail, String rawFirstName, String rawLastName) {
        String email = emailNormalizer.normalize(rawEmail);
        String firstName = requiredName(rawFirstName, FIRST_NAME_MESSAGE);
        String lastName = requiredName(rawLastName, LAST_NAME_MESSAGE);
        return new AccountData(email, firstName, lastName);
    }

    private static String requiredName(String rawName, String message) {
        String name = rawName == null ? "" : rawName.strip();
        if (name.isEmpty() || name.length() > NAME_MAX_LENGTH) {
            throw new InvalidAccountRequestException(message);
        }
        return name;
    }

    public record AccountData(String email, String firstName, String lastName) {
    }
}
