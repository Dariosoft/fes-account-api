package com.friendlyeshop.account.service;

import com.friendlyeshop.account.validation.ReturnToValidator;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class EmailLinkBuilder {
    private static final String VERIFY_EMAIL_PATH = "/auth/verify-email";

    private static final String RESET_PASSWORD_PATH = "/auth/reset-password";

    private static final String TOKEN_PARAM = "token";

    private final ReturnToValidator returnToValidator;

    public EmailLinkBuilder(ReturnToValidator returnToValidator) {
        this.returnToValidator = returnToValidator;
    }

    public String verifyEmail(String returnTo, String rawToken) {
        return build(returnTo, VERIFY_EMAIL_PATH, rawToken);
    }

    public String resetPassword(String returnTo, String rawToken) {
        return build(returnTo, RESET_PASSWORD_PATH, rawToken);
    }

    private String build(String returnTo, String path, String rawToken) {
        String allowedReturnTo = returnToValidator.requireAllowed(returnTo);
        String origin = ReturnToValidator.originOf(allowedReturnTo);
        String encodedToken = URLEncoder.encode(rawToken, StandardCharsets.UTF_8).replace("+", "%20");
        return UriComponentsBuilder.fromUriString(origin)
                .replacePath(path)
                .replaceQuery(null)
                .fragment(null)
                .queryParam(TOKEN_PARAM, encodedToken)
                .build(true)
                .toUriString();
    }
}
