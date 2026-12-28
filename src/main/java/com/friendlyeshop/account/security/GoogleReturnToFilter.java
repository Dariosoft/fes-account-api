package com.friendlyeshop.account.security;

import com.friendlyeshop.account.constants.OAuthParameters;
import com.friendlyeshop.account.validation.ReturnToValidator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

public class GoogleReturnToFilter extends OncePerRequestFilter {
    private static final String LOGIN_GOOGLE_PATH = "/accounts/login/google";

    private final ReturnToValidator returnToValidator;

    public GoogleReturnToFilter(ReturnToValidator returnToValidator) {
        this.returnToValidator = returnToValidator;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"GET".equalsIgnoreCase(request.getMethod()) || !LOGIN_GOOGLE_PATH.equals(path(request));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String returnTo = request.getParameter(OAuthParameters.RETURN_TO);
        if (!returnToValidator.isAllowed(returnTo)) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            return;
        }
        OAuthReturnToStore.save(request, returnTo);
        filterChain.doFilter(request, response);
    }

    private static String path(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
