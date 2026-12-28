package com.friendlyeshop.account.security;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.http.HttpHeaders;
import org.springframework.session.web.http.DefaultCookieSerializer;

public class SessionCookieSerializer extends DefaultCookieSerializer {
    private static final String DOMAIN_ATTRIBUTE = "Domain=";

    private final String configuredDomain;

    private final String normalizedDomain;

    public SessionCookieSerializer(String configuredDomain) {
        this.configuredDomain = configuredDomain;
        this.normalizedDomain = configuredDomain.startsWith(".")
                ? configuredDomain.substring(1)
                : configuredDomain;
        setDomainName(normalizedDomain);
    }

    @Override
    public void writeCookieValue(CookieValue cookieValue) {
        if (!configuredDomain.startsWith(".")) {
            super.writeCookieValue(cookieValue);
            return;
        }
        CookieValue wrapped = new CookieValue(
                cookieValue.getRequest(),
                new DomainRewritingResponse(cookieValue.getResponse(), normalizedDomain, configuredDomain),
                cookieValue.getCookieValue());
        wrapped.setCookieMaxAge(cookieValue.getCookieMaxAge());
        super.writeCookieValue(wrapped);
    }

    private static final class DomainRewritingResponse extends HttpServletResponseWrapper {
        private final String normalizedDomain;

        private final String configuredDomain;

        private DomainRewritingResponse(
                HttpServletResponse response, String normalizedDomain, String configuredDomain) {
            super(response);
            this.normalizedDomain = normalizedDomain;
            this.configuredDomain = configuredDomain;
        }

        @Override
        public void addHeader(String name, String value) {
            if (HttpHeaders.SET_COOKIE.equalsIgnoreCase(name) && value.contains(DOMAIN_ATTRIBUTE)) {
                super.addHeader(name, value.replace(
                        DOMAIN_ATTRIBUTE + normalizedDomain, DOMAIN_ATTRIBUTE + configuredDomain));
                return;
            }
            super.addHeader(name, value);
        }
    }
}
