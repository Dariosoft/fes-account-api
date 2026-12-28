package com.friendlyeshop.account.security;

import com.friendlyeshop.account.constants.LoginRedirects;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

@Component
public class GoogleAuthFailureHandler implements AuthenticationFailureHandler {
    private final AuthenticationSessionService authenticationSessionService;

    public GoogleAuthFailureHandler(AuthenticationSessionService authenticationSessionService) {
        this.authenticationSessionService = authenticationSessionService;
    }

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        String returnTo = OAuthReturnToStore.consume(request);
        String destination = returnTo == null ? LoginRedirects.FALLBACK_URL : returnTo;
        authenticationSessionService.invalidate(request);
        response.setStatus(HttpStatus.FOUND.value());
        response.setHeader(HttpHeaders.LOCATION, GoogleRedirects.withLoginError(destination));
    }
}
