package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.exception.EmailNotVerifiedException;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.exception.InvalidCredentialsException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.request.LoginRequest;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.validation.EmailNormalizer;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class ManualLoginServiceTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private AccountRepository accountRepository;

    private ManualLoginService service() {
        return new ManualLoginService(authenticationManager, accountRepository, new EmailNormalizer());
    }

    @Test
    void validVerifiedCredentialsAuthenticateAndReturnAccount() {
        Account account = verifiedAccount();
        when(authenticationManager.authenticate(any())).thenReturn(authentication(account));
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        Account result = service().login(new LoginRequest("  Ada@Example.COM ", "password123"));

        assertThat(result).isSameAs(account);
        verify(authenticationManager).authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                "ada@example.com", "password123"));
    }

    @Test
    void invalidEmailFailsBeforeAuthentication() {
        assertThatThrownBy(() -> service().login(new LoginRequest("not-an-email", "password123")))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("Ingresá un email válido.");
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void badCredentialsReturnsInvalidCredentials() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> service().login(new LoginRequest("ada@example.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("El email o la contraseña no son correctos.");
    }

    @Test
    void disabledAccountReturnsEmailNotVerified() {
        when(authenticationManager.authenticate(any())).thenThrow(new DisabledException("disabled"));

        assertThatThrownBy(() -> service().login(new LoginRequest("ada@example.com", "password123")))
                .isInstanceOf(EmailNotVerifiedException.class)
                .hasMessage("Debés verificar tu email antes de iniciar sesión.");
    }

    @Test
    void unexpectedPrincipalReturnsInvalidCredentials() {
        when(authenticationManager.authenticate(any()))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated("other", null, java.util.List.of()));

        assertThatThrownBy(() -> service().login(new LoginRequest("ada@example.com", "password123")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void missingAccountAfterAuthenticationReturnsInvalidCredentials() {
        Account account = verifiedAccount();
        when(authenticationManager.authenticate(any())).thenReturn(authentication(account));
        when(accountRepository.findById(account.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().login(new LoginRequest("ada@example.com", "password123")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    private static Authentication authentication(Account account) {
        AccountUserDetails principal = AccountUserDetails.from(account);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    private static Account verifiedAccount() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        account.verifyEmail(NOW);
        return account;
    }
}
