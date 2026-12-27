package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.auth.password.PasswordPolicy;
import com.friendlyeshop.account.auth.token.AccountTokenCodec;
import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.exception.AccountNotFoundException;
import com.friendlyeshop.account.exception.ExpiredTokenException;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.exception.InvalidTokenException;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.messaging.outbox.EmailOutboxWriter;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.AccountToken;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.AccountTokenRepository;
import com.friendlyeshop.account.repository.SessionRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import com.friendlyeshop.account.validation.ReturnToValidator;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {
    private static final String STORE = "http://store.example.test";

    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    private static final String ACTION_URL = "http://store.example.test/auth/reset-password?token=raw-token";

    @Mock
    private AccountTokenService accountTokenService;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private SessionService sessionService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailLinkBuilder emailLinkBuilder;

    @Mock
    private EmailOutboxWriter emailOutboxWriter;

    @Mock
    private SessionRepository sessionRepository;

    @Mock
    private AccountTokenRepository accountTokenRepository;

    private PasswordResetService service() {
        return service(passwordEncoder);
    }

    private PasswordResetService service(PasswordEncoder encoder) {
        return service(encoder, sessionService);
    }

    @Test
    void forgotRejectsInvalidEmailOrReturnToWithoutEffects() {
        assertThatThrownBy(() -> service().forgot("not-an-email", STORE))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("Ingresá un email válido.");
        assertThatThrownBy(() -> service().forgot("ada@example.com", "http://evil.example"))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El destino de retorno no es válido.");

        verifyNoInteractions(accountTokenService, accountRepository, sessionService, passwordEncoder,
                emailLinkBuilder, emailOutboxWriter);
    }

    @Test
    void forgotUnknownEmailReturnsAccountNotFoundWithoutWriting() {
        when(accountRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().forgot(" missing@example.com ", STORE))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("No existe una cuenta con ese email.");
        verify(accountTokenService, never()).issue(any(), any(), any(), any());
        verify(emailOutboxWriter, never()).enqueue(any(), any(), any(), any());
    }

    @Test
    void forgotManualAccountIssuesResetTokenAndEnqueuesPasswordResetEmail() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));
        when(accountTokenService.issue(eq(account.getId()), eq(AccountTokenType.PASSWORD_RESET),
                eq(STORE), any()))
                .thenReturn("raw-token");
        when(emailLinkBuilder.resetPassword(STORE, "raw-token")).thenReturn(ACTION_URL);

        service().forgot("  Ada@Example.COM ", STORE);

        verify(accountTokenService).issue(eq(account.getId()), eq(AccountTokenType.PASSWORD_RESET),
                eq(STORE), any());
        ArgumentCaptor<AccountEmailVariables> variables = ArgumentCaptor.forClass(AccountEmailVariables.class);
        verify(emailOutboxWriter).enqueue(
                eq(EmailTemplate.PASSWORD_RESET), eq("ada@example.com"), variables.capture(), any());
        assertThat(variables.getValue().actionUrl()).isEqualTo(ACTION_URL);
        assertThat(variables.getValue().expiresInMinutes()).isEqualTo(15);
        assertThat(variables.getValue().recipientName()).isEqualTo("Ada Lovelace");
        verifyNoInteractions(sessionService, passwordEncoder);
    }

    @Test
    void forgotGoogleAccountIssuesResetTokenAndEnqueuesPasswordResetEmail() {
        Account account = Account.openGoogle("sub", "ada@example.com", "Ada Lovelace", NOW);
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));
        when(accountTokenService.issue(eq(account.getId()), eq(AccountTokenType.PASSWORD_RESET),
                eq(STORE), any()))
                .thenReturn("raw-token");
        when(emailLinkBuilder.resetPassword(STORE, "raw-token")).thenReturn(ACTION_URL);

        service().forgot("ada@example.com", STORE);

        verify(accountTokenService).issue(eq(account.getId()), eq(AccountTokenType.PASSWORD_RESET),
                eq(STORE), any());
        ArgumentCaptor<AccountEmailVariables> variables = ArgumentCaptor.forClass(AccountEmailVariables.class);
        verify(emailOutboxWriter).enqueue(
                eq(EmailTemplate.PASSWORD_RESET), eq("ada@example.com"), variables.capture(), any());
        assertThat(variables.getValue().recipientName()).isEqualTo("Ada Lovelace");
    }

    @Test
    void forgotPropagatesOutboxUnavailableException() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));
        when(accountTokenService.issue(any(), any(), any(), any())).thenReturn("raw-token");
        when(emailLinkBuilder.resetPassword(any(), any())).thenReturn(ACTION_URL);
        doThrow(new OutboxUnavailableException(new RuntimeException("down")))
                .when(emailOutboxWriter).enqueue(any(), any(), any(), any());

        assertThatThrownBy(() -> service().forgot("ada@example.com", STORE))
                .isInstanceOf(OutboxUnavailableException.class);
    }

    @Test
    void resetReplacesPasswordMarksEmailVerifiedOpensSessionAndRejectsPreviousPassword() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String oldHash = encoder.encode("old-password123");
        Account account = Account.openManual(
                "ada@example.com", oldHash, "Ada", "Lovelace", null, NOW);
        AccountToken token = AccountToken.issue(
                account.getId(), AccountTokenType.PASSWORD_RESET, "hash", STORE, NOW);
        when(accountTokenService.consume(eq("raw-token"), eq(AccountTokenType.PASSWORD_RESET), any()))
                .thenReturn(token);
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        Session session = Session.open(account.getId(), NOW);
        when(sessionService.open(account.getId())).thenReturn(session);

        FlowResult result = service(encoder).reset("raw-token", "new-password123");

        assertThat(result.returnTo()).isEqualTo(STORE);
        assertThat(result.sessionId()).isEqualTo(session.getId());
        assertThat(account.getPasswordHash()).isNotEqualTo(oldHash);
        assertThat(encoder.matches("new-password123", account.getPasswordHash())).isTrue();
        assertThat(encoder.matches("old-password123", account.getPasswordHash())).isFalse();
        assertThat(account.isEmailVerified()).isTrue();
        assertThat(account.getGoogleSub()).isNull();
        verify(accountRepository).save(account);
        verify(sessionService).open(account.getId());
    }

    @Test
    void resetOnGoogleAccountKeepsIdentityAndPreviousSessions() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        Account account = Account.openGoogle("google-sub", "ada@example.com", "Ada Lovelace", NOW);
        Session previous = Session.open(account.getId(), Instant.now().minusSeconds(60));
        AccountToken token = AccountToken.issue(
                account.getId(), AccountTokenType.PASSWORD_RESET, "hash", STORE, NOW);
        when(accountTokenService.consume(eq("raw-token"), eq(AccountTokenType.PASSWORD_RESET), any()))
                .thenReturn(token);
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(sessionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        SessionService realSessionService = new SessionService(sessionRepository, accountRepository);

        FlowResult result = service(encoder, realSessionService).reset("raw-token", "new-password123");

        assertThat(account.getGoogleSub()).isEqualTo("google-sub");
        assertThat(account.isEmailVerified()).isTrue();
        assertThat(encoder.matches("new-password123", account.getPasswordHash())).isTrue();
        assertThat(previous.isValid(Instant.now().plusSeconds(1))).isTrue();
        assertThat(result.sessionId()).isNotEqualTo(previous.getId());
        verify(sessionRepository).save(any(Session.class));
        verify(sessionRepository, never()).delete(any());
    }

    @Test
    void resetRejectsPasswordOutsidePolicyWithoutConsumingTokenOrChanges() {
        assertThatThrownBy(() -> service().reset("raw-token", "short"))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("La contraseña debe tener entre 8 y 128 caracteres.");

        verifyNoInteractions(accountTokenService, accountRepository, sessionService, passwordEncoder,
                emailLinkBuilder, emailOutboxWriter);
    }

    @Test
    void resetPropagatesInvalidAndExpiredTokenWithoutChanges() {
        when(accountTokenService.consume(eq("bad"), eq(AccountTokenType.PASSWORD_RESET), any()))
                .thenThrow(new InvalidTokenException());
        when(accountTokenService.consume(eq("expired"), eq(AccountTokenType.PASSWORD_RESET), any()))
                .thenThrow(new ExpiredTokenException());

        assertThatThrownBy(() -> service().reset("bad", "new-password123"))
                .isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> service().reset("expired", "new-password123"))
                .isInstanceOf(ExpiredTokenException.class);

        verifyNoInteractions(accountRepository, sessionService, passwordEncoder,
                emailLinkBuilder, emailOutboxWriter);
    }

    @Test
    void concurrentResetWithSameTokenSucceedsOnlyOnce() throws Exception {
        Account account = Account.openManual(
                "ada@example.com", "old-hash", "Ada", "Lovelace", null, NOW);
        String rawToken = "concurrent-reset-token";
        AccountTokenCodec codec = new AccountTokenCodec();
        AccountToken token = AccountToken.issue(
                account.getId(), AccountTokenType.PASSWORD_RESET, codec.hash(rawToken), STORE, Instant.now());
        ReentrantLock lock = new ReentrantLock();
        when(accountTokenRepository.findByTokenHashForUpdate(codec.hash(rawToken))).thenAnswer(invocation -> {
            lock.lock();
            return Optional.of(token);
        });
        when(accountTokenRepository.save(any(AccountToken.class))).thenAnswer(invocation -> {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
            return invocation.getArgument(0);
        });
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(passwordEncoder.encode("new-password123")).thenReturn("new-hash");
        when(sessionService.open(account.getId()))
                .thenAnswer(invocation -> Session.open(account.getId(), Instant.now()));
        AccountTokenService realTokenService = new AccountTokenService(accountTokenRepository, codec);
        PasswordResetService service = new PasswordResetService(
                realTokenService,
                accountRepository,
                sessionService,
                passwordEncoder,
                new PasswordPolicy(),
                emailLinkBuilder,
                emailOutboxWriter,
                new EmailNormalizer(),
                new ReturnToValidator(properties()));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> attempt = () -> {
            ready.countDown();
            start.await();
            try {
                service.reset(rawToken, "new-password123");
                return true;
            } catch (InvalidTokenException exception) {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
                return false;
            }
        };
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(attempt);
            Future<Boolean> second = executor.submit(attempt);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            Boolean firstResult = first.get(10, TimeUnit.SECONDS);
            Boolean secondResult = second.get(10, TimeUnit.SECONDS);
            assertThat(List.of(firstResult, secondResult)).containsExactlyInAnyOrder(true, false);
            verify(passwordEncoder).encode("new-password123");
            verify(accountRepository).save(account);
            verify(sessionService).open(account.getId());
        } finally {
            executor.shutdownNow();
        }
    }

    private PasswordResetService service(PasswordEncoder encoder, SessionService customSessionService) {
        return new PasswordResetService(
                accountTokenService,
                accountRepository,
                customSessionService,
                encoder,
                new PasswordPolicy(),
                emailLinkBuilder,
                emailOutboxWriter,
                new EmailNormalizer(),
                new ReturnToValidator(properties()));
    }

    private static AuthProperties properties() {
        AuthProperties properties = new AuthProperties();
        properties.setGoogleClientId("id");
        properties.setGoogleClientSecret("secret");
        properties.setSessionCookieDomain(".example.test");
        properties.setBrowserOrigins(List.of(STORE));
        properties.setPublicApiBaseUrl("http://api.example.test");
        return properties;
    }
}
