package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.exception.EmailNotVerifiedException;
import com.friendlyeshop.account.exception.InvalidCredentialsException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.dto.request.LoginRequest;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class ManualLoginServiceTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private SessionService sessionService;

    private ManualLoginService service() {
        return new ManualLoginService(accountRepository, passwordEncoder, sessionService, new EmailNormalizer());
    }

    @Test
    void validVerifiedCredentialsOpenANewSessionAndReturnAuthenticatedResponse() {
        Account account = verifiedAccount();
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("password123", account.getPasswordHash())).thenReturn(true);
        Session session = Session.open(account.getId(), NOW);
        when(sessionService.open(account.getId())).thenReturn(session);

        ManualLoginService.LoginResult result = service().login(
                new LoginRequest("  Ada@Example.COM ", "password123"));

        assertThat(result.sessionId()).isEqualTo(session.getId());
        assertThat(result.response().authenticated()).isTrue();
        assertThat(result.response().id()).isEqualTo(account.getId());
        assertThat(result.response().email()).isEqualTo("ada@example.com");
        assertThat(result.response().name()).isEqualTo("Ada Lovelace");
        verify(sessionService).open(account.getId());
    }

    @Test
    void unknownEmailReturnsInvalidCredentialsWithoutSession() {
        when(accountRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().login(new LoginRequest("missing@example.com", "password123")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("El email o la contraseña no son correctos.");
        verify(sessionService, never()).open(any());
    }

    @Test
    void wrongPasswordReturnsInvalidCredentialsWithoutSession() {
        Account account = verifiedAccount();
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("wrong-password", account.getPasswordHash())).thenReturn(false);

        assertThatThrownBy(() -> service().login(new LoginRequest("ada@example.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(sessionService, never()).open(any());
    }

    @Test
    void googleAccountWithoutPasswordReturnsInvalidCredentialsWithoutSession() {
        Account account = Account.openGoogle("sub", "ada@example.com", "Ada Lovelace", NOW);
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service().login(new LoginRequest("ada@example.com", "password123")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(passwordEncoder, never()).matches(any(), any());
        verify(sessionService, never()).open(any());
    }

    @Test
    void unverifiedAccountReturnsEmailNotVerifiedWithoutSession() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("password123", "hash")).thenReturn(true);

        assertThatThrownBy(() -> service().login(new LoginRequest("ada@example.com", "password123")))
                .isInstanceOf(EmailNotVerifiedException.class)
                .hasMessage("Debés verificar tu email antes de iniciar sesión.");
        verify(sessionService, never()).open(any());
    }

    private static Account verifiedAccount() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        account.verifyEmail(NOW);
        return account;
    }
}
