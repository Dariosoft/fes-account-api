package com.friendlyeshop.account.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import com.friendlyeshop.account.constants.LoginRedirects;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.AuthenticationException;

class GoogleAuthFailureHandlerTest {
    private static final String STORE = "http://store.example.test";

    private final AuthenticationSessionService sessionService = mock(AuthenticationSessionService.class);

    private final GoogleAuthFailureHandler handler = new GoogleAuthFailureHandler(sessionService);

    @Test
    void redirectsToStoredReturnToWithLoginErrorAndInvalidatesSession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        OAuthReturnToStore.save(request, STORE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationFailure(request, response, new AuthenticationException("failed") { });

        verify(sessionService).invalidate(request);
        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getHeader("Location")).isEqualTo(STORE + "?login_error=1");
        assertThat(request.getSession(false).getAttribute(OAuthReturnToStore.SESSION_ATTRIBUTE)).isNull();
    }

    @Test
    void withoutReturnToUsesFallbackUrl() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationFailure(request, response, new AuthenticationException("failed") { });

        assertThat(response.getHeader("Location")).isEqualTo(LoginRedirects.FALLBACK_URL + "?login_error=1");
    }
}
