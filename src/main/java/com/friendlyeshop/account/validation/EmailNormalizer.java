package com.friendlyeshop.account.validation;

import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class EmailNormalizer {
    static final String INVALID_MESSAGE = "Ingresá un email válido.";

    private static final int MAX_LENGTH = 320;

    public String normalize(String rawEmail) {
        if (rawEmail == null) {
            throw new InvalidAccountRequestException(INVALID_MESSAGE);
        }
        String normalized = rawEmail.strip().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > MAX_LENGTH || !isValidEmail(normalized)) {
            throw new InvalidAccountRequestException(INVALID_MESSAGE);
        }
        return normalized;
    }

    private static boolean isValidEmail(String email) {
        int atIndex = email.indexOf('@');
        if (atIndex <= 0 || atIndex != email.lastIndexOf('@') || atIndex == email.length() - 1) {
            return false;
        }
        if (email.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }
        String domain = email.substring(atIndex + 1);
        int lastDotIndex = domain.lastIndexOf('.');
        return lastDotIndex > 0 && lastDotIndex < domain.length() - 1;
    }
}
