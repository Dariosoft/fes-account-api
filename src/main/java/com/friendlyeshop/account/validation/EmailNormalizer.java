package com.friendlyeshop.account.validation;

import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class EmailNormalizer {
    static final String INVALID_MESSAGE = "Ingresá un email válido.";

    private static final int MAX_LENGTH = 320;

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    public String normalize(String rawEmail) {
        if (rawEmail == null) {
            throw new InvalidAccountRequestException(INVALID_MESSAGE);
        }
        String normalized = rawEmail.strip().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > MAX_LENGTH || !EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new InvalidAccountRequestException(INVALID_MESSAGE);
        }
        return normalized;
    }
}
