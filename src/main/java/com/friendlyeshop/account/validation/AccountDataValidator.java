package com.friendlyeshop.account.validation;

import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class AccountDataValidator {
    static final String FIRST_NAME_MESSAGE = "El nombre debe tener entre 1 y 80 caracteres.";

    static final String LAST_NAME_MESSAGE = "El apellido debe tener entre 1 y 80 caracteres.";

    static final String PHONE_MESSAGE =
            "El teléfono debe tener hasta 30 caracteres y solo puede contener números, espacios, +, - y paréntesis.";

    private static final int NAME_MAX_LENGTH = 80;

    private static final int PHONE_MAX_LENGTH = 30;

    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9 +()\\-]+$");

    private final EmailNormalizer emailNormalizer;

    public AccountDataValidator(EmailNormalizer emailNormalizer) {
        this.emailNormalizer = emailNormalizer;
    }

    public AccountData validate(String rawEmail, String rawFirstName, String rawLastName, String rawPhone) {
        String email = emailNormalizer.normalize(rawEmail);
        String firstName = requiredName(rawFirstName, FIRST_NAME_MESSAGE);
        String lastName = requiredName(rawLastName, LAST_NAME_MESSAGE);
        return new AccountData(email, firstName, lastName, optionalPhone(rawPhone));
    }

    private static String requiredName(String rawName, String message) {
        String name = rawName == null ? "" : rawName.strip();
        if (name.isEmpty() || name.length() > NAME_MAX_LENGTH) {
            throw new InvalidAccountRequestException(message);
        }
        return name;
    }

    private static String optionalPhone(String rawPhone) {
        String phone = rawPhone == null ? "" : rawPhone.strip();
        if (phone.isEmpty()) {
            return null;
        }
        if (phone.length() > PHONE_MAX_LENGTH || !PHONE_PATTERN.matcher(phone).matches()) {
            throw new InvalidAccountRequestException(PHONE_MESSAGE);
        }
        return phone;
    }

    public record AccountData(String email, String firstName, String lastName, String phone) {
    }
}
