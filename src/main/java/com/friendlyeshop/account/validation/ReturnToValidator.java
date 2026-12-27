package com.friendlyeshop.account.validation;

import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import java.net.URI;
import org.springframework.stereotype.Component;

@Component
public class ReturnToValidator {
    static final String INVALID_MESSAGE = "El destino de retorno no es válido.";

    private final AuthProperties authProperties;

    public ReturnToValidator(AuthProperties authProperties) {
        this.authProperties = authProperties;
    }

    public boolean isAllowed(String returnTo) {
        if (returnTo == null || returnTo.isBlank()) {
            return false;
        }
        String candidate = originOf(returnTo);
        return candidate != null
                && authProperties.getBrowserOrigins().stream()
                        .map(ReturnToValidator::originOf)
                        .anyMatch(candidate::equals);
    }

    public String requireAllowed(String returnTo) {
        if (!isAllowed(returnTo)) {
            throw new InvalidAccountRequestException(INVALID_MESSAGE);
        }
        return returnTo;
    }

    public static String originOf(String url) {
        try {
            URI uri = URI.create(url);
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            return uri.getPort() == -1
                    ? uri.getScheme() + "://" + uri.getHost()
                    : uri.getScheme() + "://" + uri.getHost() + ":" + uri.getPort();
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
