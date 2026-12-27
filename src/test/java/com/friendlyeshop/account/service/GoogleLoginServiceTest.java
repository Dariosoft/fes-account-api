package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.client.oauth.GoogleOAuthClient;
import com.friendlyeshop.account.client.oauth.OAuthStateCodec;
import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.dto.in.GoogleProfileDetails;
import com.friendlyeshop.account.model.dto.out.CompletedLoginResponse;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.SessionRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import com.friendlyeshop.account.validation.ReturnToValidator;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GoogleLoginServiceTest {
    private static final String STORE = "http://store.example.test";

    @Mock
    private GoogleOAuthClient googleOAuthClient;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private SessionRepository sessionRepository;

    private final Map<String, Account> accountsBySubject = new HashMap<>();

    private final Map<String, Account> accountsByEmail = new HashMap<>();

    private final Map<UUID, Session> sessionsById = new HashMap<>();

    private SessionService sessionService;

    private GoogleLoginService service;

    @BeforeEach
    void setUp() {
        sessionService = new SessionService(sessionRepository, accountRepository);
        service = new GoogleLoginService(
                new ReturnToValidator(properties()),
                new EmailNormalizer(),
                googleOAuthClient,
                accountRepository,
                sessionService);
    }

    @Test
    void allowedOriginReturnsGoogleUrlCarryingTheReturnTo() {
        when(googleOAuthClient.authorizationUrl(any())).thenAnswer(invocation -> {
            String state = invocation.getArgument(0);
            return "https://accounts.google.com/o/oauth2/v2/auth?state=" + state;
        });

        Optional<String> redirectUrl = service.start(STORE);

        assertThat(redirectUrl).isPresent();
        assertThat(redirectUrl.get()).startsWith("https://accounts.google.com/");
        String state = redirectUrl.get().substring(redirectUrl.get().indexOf("state=") + "state=".length());
        assertThat(OAuthStateCodec.returnTo(state)).contains(STORE);
    }

    @Test
    void allowedOriginWithPathIsAcceptedAndKeepsThePath() {
        when(googleOAuthClient.authorizationUrl(any())).thenAnswer(invocation -> {
            String state = invocation.getArgument(0);
            return "https://accounts.google.com/o/oauth2/v2/auth?state=" + state;
        });

        String returnTo = STORE + "/catalog";
        Optional<String> redirectUrl = service.start(returnTo);

        assertThat(redirectUrl).isPresent();
        String state = redirectUrl.get().substring(redirectUrl.get().indexOf("state=") + "state=".length());
        assertThat(OAuthStateCodec.returnTo(state)).contains(returnTo);
    }

    @Test
    void missingOrForeignOriginDoesNotCallGoogle() {
        assertThat(service.start(null)).isEmpty();
        assertThat(service.start("http://evil.example")).isEmpty();
        assertThat(service.start("http://evil.example/catalog")).isEmpty();
        verify(googleOAuthClient, never()).authorizationUrl(any());
    }

    @Test
    void firstLoginCreatesVerifiedGoogleAccountAndLaterLoginReusesItWithoutUpdatingProfile() {
        rememberAccounts();
        when(googleOAuthClient.exchangeCode("code"))
                .thenReturn(Optional.of(GoogleProfileDetails.from(
                        "sub-1", " Ada@Example.COM ", "Ada Lovelace")));
        String state = OAuthStateCodec.encode(STORE);

        CompletedLoginResponse first = service.complete("code", state);
        when(googleOAuthClient.exchangeCode("code"))
                .thenReturn(Optional.of(GoogleProfileDetails.from(
                        "sub-1", "new@example.com", "New Name")));
        CompletedLoginResponse second = service.complete("code", state);

        assertThat(first.success()).isTrue();
        assertThat(second.success()).isTrue();
        assertThat(second.redirectUrl()).isEqualTo(STORE);
        assertThat(accountsBySubject).hasSize(1);
        Account account = accountsBySubject.get("sub-1");
        assertThat(account.getEmail()).isEqualTo("ada@example.com");
        assertThat(account.getFirstName()).isEqualTo("Ada Lovelace");
        assertThat(account.getLastName()).isNull();
        assertThat(account.isEmailVerified()).isTrue();
        assertThat(sessionsById.get(first.sessionId()).isValid(Instant.now().plusSeconds(5))).isTrue();
        assertThat(sessionsById.get(second.sessionId()).isValid(Instant.now().plusSeconds(5))).isTrue();
        assertThat(first.sessionId()).isNotEqualTo(second.sessionId());
        verify(accountRepository, times(1)).save(any());
    }

    @Test
    void existingGoogleSubjectReusesItsAccountWithoutTouchingTheEmailOwner() {
        rememberAccounts();
        Instant now = Instant.now();
        Account linked = Account.openGoogle("sub-1", "linked@example.com", "Linked", now);
        accountsBySubject.put("sub-1", linked);
        accountsByEmail.put("linked@example.com", linked);
        Account emailOwner = Account.openManual(
                "new@example.com", "hash", "Owner", "User", null, now);
        accountsByEmail.put("new@example.com", emailOwner);
        when(googleOAuthClient.exchangeCode("code"))
                .thenReturn(Optional.of(GoogleProfileDetails.from(
                        "sub-1", "new@example.com", "New Name")));

        CompletedLoginResponse result = service.complete("code", OAuthStateCodec.encode(STORE));

        assertThat(result.success()).isTrue();
        assertThat(linked.getEmail()).isEqualTo("linked@example.com");
        assertThat(linked.getFirstName()).isEqualTo("Linked");
        assertThat(emailOwner.getEmail()).isEqualTo("new@example.com");
        assertThat(emailOwner.getFirstName()).isEqualTo("Owner");
        assertThat(emailOwner.getLastName()).isEqualTo("User");
        assertThat(emailOwner.getGoogleSub()).isNull();
        verify(accountRepository, never()).findByEmail(any());
        verify(accountRepository, never()).save(any());
    }

    @Test
    void newGoogleSubjectLinksAndVerifiesExistingManualAccountByEmail() {
        rememberAccounts();
        Instant now = Instant.now();
        Account manual = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, now);
        accountsByEmail.put("ada@example.com", manual);
        when(googleOAuthClient.exchangeCode("code"))
                .thenReturn(Optional.of(GoogleProfileDetails.from(
                        "sub-new", " Ada@Example.COM ", "Ignored Google Name")));

        CompletedLoginResponse result = service.complete("code", OAuthStateCodec.encode(STORE));

        assertThat(result.success()).isTrue();
        assertThat(manual.getGoogleSub()).isEqualTo("sub-new");
        assertThat(manual.isEmailVerified()).isTrue();
        assertThat(manual.getEmail()).isEqualTo("ada@example.com");
        assertThat(manual.getPasswordHash()).isEqualTo("hash");
        assertThat(manual.getFirstName()).isEqualTo("Ada");
        assertThat(manual.getLastName()).isEqualTo("Lovelace");
        assertThat(accountsBySubject.get("sub-new")).isSameAs(manual);
        verify(accountRepository).save(manual);
        assertThat(sessionsById).hasSize(1);
    }

    @Test
    void newGoogleSubjectDoesNotOverwriteAccountLinkedToAnotherGoogleSubject() {
        rememberAccounts();
        Account existing = Account.openGoogle("other-sub", "ada@example.com", "Ada", Instant.now());
        accountsBySubject.put("other-sub", existing);
        accountsByEmail.put("ada@example.com", existing);
        when(googleOAuthClient.exchangeCode("code"))
                .thenReturn(Optional.of(GoogleProfileDetails.from(
                        "sub-new", "ada@example.com", "Ada")));

        CompletedLoginResponse result = service.complete("code", OAuthStateCodec.encode(STORE));

        assertThat(result.success()).isFalse();
        assertThat(result.sessionId()).isNull();
        assertThat(result.redirectUrl()).startsWith(STORE).contains("login_error=1");
        assertThat(existing.getGoogleSub()).isEqualTo("other-sub");
        assertThat(existing.getEmail()).isEqualTo("ada@example.com");
        assertThat(accountsBySubject).hasSize(1);
        verify(accountRepository, never()).save(any());
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void failedGoogleExchangeRedirectsWithLoginErrorAndCreatesNothing() {
        when(googleOAuthClient.exchangeCode("cancel")).thenReturn(Optional.empty());

        CompletedLoginResponse result = service.complete("cancel", OAuthStateCodec.encode(STORE));

        assertThat(result.success()).isFalse();
        assertThat(result.sessionId()).isNull();
        assertThat(result.redirectUrl()).startsWith(STORE).contains("login_error=1");
        verify(accountRepository, never()).save(any());
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void invalidStateFailsWithoutOpeningASession() {
        CompletedLoginResponse result = service.complete("code", "not-a-state");

        assertThat(result.success()).isFalse();
        assertThat(result.redirectUrl()).isEqualTo("http://localhost");
        verify(sessionRepository, never()).save(any());
    }

    private void rememberAccounts() {
        lenient().when(accountRepository.findByGoogleSub(any())).thenAnswer(invocation ->
                Optional.ofNullable(accountsBySubject.get(invocation.getArgument(0))));
        lenient().when(accountRepository.findByEmail(any())).thenAnswer(invocation ->
                Optional.ofNullable(accountsByEmail.get(invocation.getArgument(0))));
        lenient().when(accountRepository.save(any())).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            if (account.getGoogleSub() != null) {
                accountsBySubject.put(account.getGoogleSub(), account);
            }
            accountsByEmail.put(account.getEmail(), account);
            return account;
        });
        lenient().when(sessionRepository.save(any())).thenAnswer(invocation -> {
            Session session = invocation.getArgument(0);
            sessionsById.put(session.getId(), session);
            return session;
        });
    }

    private static AuthProperties properties() {
        AuthProperties properties = new AuthProperties();
        properties.setGoogleClientId("id");
        properties.setGoogleClientSecret("secret");
        properties.setSessionCookieDomain(".example.test");
        properties.setBrowserOrigins(List.of(STORE, "http://panel.example.test"));
        properties.setPublicApiBaseUrl("http://api.example.test");
        return properties;
    }
}
