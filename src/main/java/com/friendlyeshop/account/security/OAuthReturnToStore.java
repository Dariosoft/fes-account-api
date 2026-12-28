package com.friendlyeshop.account.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

final class OAuthReturnToStore {
    static final String SESSION_ATTRIBUTE = OAuthReturnToStore.class.getName() + ".returnTo";

    private OAuthReturnToStore() {
    }

    static void save(HttpServletRequest request, String returnTo) {
        request.getSession(true).setAttribute(SESSION_ATTRIBUTE, returnTo);
    }

    static String consume(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(SESSION_ATTRIBUTE);
        session.removeAttribute(SESSION_ATTRIBUTE);
        return value instanceof String returnTo ? returnTo : null;
    }
}
