package com.friendlyeshop.account.security;

import com.friendlyeshop.account.constants.LoginRedirects;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.in.GoogleProfileDetails;
import com.friendlyeshop.account.service.GoogleLoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

@Component
public class GoogleAuthSuccessHandler implements AuthenticationSuccessHandler {
    private static final String CLAIM_SUB = "sub";

    private static final String CLAIM_EMAIL = "email";

    private static final String CLAIM_NAME = "name";

    private final GoogleLoginService googleLoginService;

    private final AuthenticationSessionService authenticationSessionService;

    public GoogleAuthSuccessHandler(
            GoogleLoginService googleLoginService,
            AuthenticationSessionService authenticationSessionService) {
        this.googleLoginService = googleLoginService;
        this.authenticationSessionService = authenticationSessionService;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException {
        String returnTo = OAuthReturnToStore.consume(request);
        String destination = returnTo == null ? LoginRedirects.FALLBACK_URL : returnTo;
        if (!(authentication.getPrincipal() instanceof OAuth2User oauthUser)) {
            fail(request, response, destination);
            return;
        }
        Optional<Account> account = googleLoginService.resolveAccount(profile(oauthUser.getAttributes()));
        if (account.isEmpty()) {
            fail(request, response, destination);
            return;
        }
        authenticationSessionService.open(request, response, account.get());
        redirect(response, destination);
    }

    private void fail(HttpServletRequest request, HttpServletResponse response, String destination)
            throws IOException {
        authenticationSessionService.invalidate(request);
        redirect(response, GoogleRedirects.withLoginError(destination));
    }

    private static GoogleProfileDetails profile(Map<String, Object> attributes) {
        String subject = text(attributes.get(CLAIM_SUB));
        String email = text(attributes.get(CLAIM_EMAIL));
        String name = text(attributes.get(CLAIM_NAME));
        if (name == null || name.isBlank()) {
            name = email;
        }
        return GoogleProfileDetails.from(subject, email, name);
    }

    private static String text(Object value) {
        return value instanceof String text ? text : null;
    }

    private static void redirect(HttpServletResponse response, String location) {
        response.setStatus(HttpStatus.FOUND.value());
        response.setHeader(HttpHeaders.LOCATION, location);
    }
}
