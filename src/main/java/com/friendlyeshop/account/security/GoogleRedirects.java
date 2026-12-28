package com.friendlyeshop.account.security;

import com.friendlyeshop.account.constants.OAuthParameters;
import org.springframework.web.util.UriComponentsBuilder;

final class GoogleRedirects {
    private GoogleRedirects() {
    }

    static String withLoginError(String returnTo) {
        return UriComponentsBuilder.fromUriString(returnTo)
                .queryParam(OAuthParameters.LOGIN_ERROR, OAuthParameters.LOGIN_ERROR_VALUE)
                .build(true)
                .toUriString();
    }
}
