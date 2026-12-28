package com.friendlyeshop.account.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.validation.ReturnToValidator;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class GoogleReturnToFilterTest {
    private static final String STORE = "http://store.example.test";

    private final ReturnToValidator validator = mock(ReturnToValidator.class);

    private final GoogleReturnToFilter filter = new GoogleReturnToFilter(validator);

    @Test
    void validReturnToIsStoredInSessionAndContinuesChain() throws Exception {
        when(validator.isAllowed(STORE)).thenReturn(true);
        MockHttpServletRequest request = request("GET", "/accounts/login/google");
        request.setParameter("return_to", STORE);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(request.getSession(false)).isNotNull();
        assertThat(request.getSession(false).getAttribute(OAuthReturnToStore.SESSION_ATTRIBUTE))
                .isEqualTo(STORE);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void invalidReturnToReturns400WithoutLocationOrChain() throws Exception {
        when(validator.isAllowed("http://evil.example")).thenReturn(false);
        MockHttpServletRequest request = request("GET", "/accounts/login/google");
        request.setParameter("return_to", "http://evil.example");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verifyNoInteractions(chain);
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getHeader("Location")).isNull();
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void ignoresOtherPathsAndMethods() throws Exception {
        MockHttpServletRequest callback = request("GET", "/accounts/login/google/callback");
        MockHttpServletResponse callbackResponse = new MockHttpServletResponse();
        FilterChain callbackChain = mock(FilterChain.class);
        filter.doFilter(callback, callbackResponse, callbackChain);

        MockHttpServletRequest post = request("POST", "/accounts/login/google");
        MockHttpServletResponse postResponse = new MockHttpServletResponse();
        FilterChain postChain = mock(FilterChain.class);
        filter.doFilter(post, postResponse, postChain);

        verify(callbackChain).doFilter(callback, callbackResponse);
        verify(postChain).doFilter(post, postResponse);
        verifyNoInteractions(validator);
    }

    private static MockHttpServletRequest request(String method, String path) {
        return new MockHttpServletRequest(method, path);
    }
}
