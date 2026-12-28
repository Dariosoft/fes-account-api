package com.friendlyeshop.account.security;

import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.constants.AuthCookies;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;

public final class SameSiteCsrfTokenRepository implements CsrfTokenRepository {
    private static final String REMOVED_ATTRIBUTE =
            CookieCsrfTokenRepository.class.getName() + ".REMOVED";

    private final CookieCsrfTokenRepository delegate;

    private final AuthProperties authProperties;

    public SameSiteCsrfTokenRepository(CookieCsrfTokenRepository delegate, AuthProperties authProperties) {
        this.delegate = delegate;
        this.authProperties = authProperties;
    }

    @Override
    public CsrfToken generateToken(HttpServletRequest request) {
        return delegate.generateToken(request);
    }

    @Override
    public void saveToken(CsrfToken token, HttpServletRequest request, HttpServletResponse response) {
        String value = token == null ? "" : token.getToken();
        ResponseCookie.ResponseCookieBuilder cookie = ResponseCookie.from(AuthCookies.CSRF, value)
                // CSRF cookie must stay readable by JS so frontends can send X-XSRF-TOKEN.
                .httpOnly(false) // NOSONAR
                .path("/")
                .domain(authProperties.getSessionCookieDomain())
                .sameSite("Lax")
                .secure(authProperties.isCookieSecure());
        if (token == null) {
            cookie.maxAge(Duration.ZERO);
            request.setAttribute(REMOVED_ATTRIBUTE, Boolean.TRUE);
        } else {
            request.removeAttribute(REMOVED_ATTRIBUTE);
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.build().toString());
    }

    @Override
    public CsrfToken loadToken(HttpServletRequest request) {
        return delegate.loadToken(request);
    }
}
