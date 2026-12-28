package com.friendlyeshop.account.constants;

import java.time.Duration;

public final class AuthCookies {
    public static final String SESSION = "fes_session";

    public static final String CSRF = "XSRF-TOKEN";

    public static final String CSRF_HEADER = "X-XSRF-TOKEN";

    public static final Duration SESSION_MAX_AGE = Duration.ofDays(30);

    private AuthCookies() {
    }
}
