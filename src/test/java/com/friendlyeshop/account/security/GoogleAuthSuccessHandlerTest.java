package com.friendlyeshop.account.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.constants.LoginRedirects;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.in.GoogleProfileDetails;
import com.friendlyeshop.account.service.GoogleLoginService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

class GoogleAuthSuccessHandlerTest {
    private static final String STORE = "http://store.example.test";

    private final GoogleLoginService googleLoginService = mock(GoogleLoginService.class);

    private final AuthenticationSessionService sessionService = mock(AuthenticationSessionService.class);

    private final GoogleAuthSuccessHandler handler =
            new GoogleAuthSuccessHandler(googleLoginService, sessionService);

    @Test
    void resolvesAccountOpensSessionAndRedirectsToStoredReturnTo() throws Exception {
        Account account = Account.openGoogle(
                "sub", "ada@example.com", "Ada", Instant.now());
        when(googleLoginService.resolveAccount(any())).thenReturn(Optional.of(account));
        MockHttpServletRequest request = new MockHttpServletRequest();
        OAuthReturnToStore.save(request, STORE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication("sub", "ada@example.com", "Ada"));

        ArgumentCaptor<GoogleProfileDetails> profile = ArgumentCaptor.forClass(GoogleProfileDetails.class);
        verify(googleLoginService).resolveAccount(profile.capture());
        assertThat(profile.getValue()).isEqualTo(
                GoogleProfileDetails.from("sub", "ada@example.com", "Ada"));
        verify(sessionService).open(request, response, account);
        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getHeader("Location")).isEqualTo(STORE);
        assertThat(request.getSession(false).getAttribute(OAuthReturnToStore.SESSION_ATTRIBUTE)).isNull();
    }

    @Test
    void missingNameFallsBackToEmailAndMissingReturnToUsesFallbackUrl() throws Exception {
        Account account = Account.openGoogle(
                "sub", "ada@example.com", "Ada", Instant.now());
        when(googleLoginService.resolveAccount(any())).thenReturn(Optional.of(account));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication("sub", "ada@example.com", " "));

        ArgumentCaptor<GoogleProfileDetails> profile = ArgumentCaptor.forClass(GoogleProfileDetails.class);
        verify(googleLoginService).resolveAccount(profile.capture());
        assertThat(profile.getValue().name()).isEqualTo("ada@example.com");
        assertThat(response.getHeader("Location")).isEqualTo(LoginRedirects.FALLBACK_URL);
    }

    @Test
    void failedResolutionInvalidatesSessionAndRedirectsWithLoginError() throws Exception {
        when(googleLoginService.resolveAccount(any())).thenReturn(Optional.empty());
        MockHttpServletRequest request = new MockHttpServletRequest();
        OAuthReturnToStore.save(request, STORE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication("sub", "ada@example.com", "Ada"));

        verify(sessionService).invalidate(request);
        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getHeader("Location")).isEqualTo(STORE + "?login_error=1");
    }

    @Test
    void nonOAuthPrincipalIsTreatedAsFailure() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        OAuthReturnToStore.save(request, STORE);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(
                request, response, UsernamePasswordAuthenticationToken.authenticated("user", null, List.of()));

        verify(sessionService).invalidate(request);
        assertThat(response.getHeader("Location")).isEqualTo(STORE + "?login_error=1");
    }

    private static OAuth2AuthenticationToken authentication(String sub, String email, String name) {
        OAuth2User user = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("sub", sub, "email", email, "name", name),
                "sub");
        return new OAuth2AuthenticationToken(user, user.getAuthorities(), "google");
    }
}
