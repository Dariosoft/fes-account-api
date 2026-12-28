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
import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.exception.ExpiredTokenException;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.exception.InvalidTokenException;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.messaging.outbox.EmailOutboxWriter;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.AccountToken;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import com.friendlyeshop.account.validation.ReturnToValidator;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {
    private static final String STORE = "http://store.example.test";

    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Mock
    private AccountTokenService accountTokenService;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private EmailLinkBuilder emailLinkBuilder;

    @Mock
    private EmailOutboxWriter emailOutboxWriter;

    private EmailVerificationService service() {
        AuthProperties properties = new AuthProperties();
        properties.setGoogleClientId("id");
        properties.setGoogleClientSecret("secret");
        properties.setSessionCookieDomain(".example.test");
        properties.setBrowserOrigins(List.of(STORE));
        properties.setPublicApiBaseUrl("http://api.example.test");
        return new EmailVerificationService(
                accountTokenService,
                accountRepository,
                emailLinkBuilder,
                emailOutboxWriter,
                new EmailNormalizer(),
                new ReturnToValidator(properties));
    }

    @Test
    void verifyConsumesTokenMarksEmailVerifiedAndReturnsReturnToWithAccount() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        AccountToken token = AccountToken.issue(
                account.getId(), AccountTokenType.EMAIL_VERIFICATION, "hash", STORE, NOW);
        when(accountTokenService.consume(eq("raw-token"), eq(AccountTokenType.EMAIL_VERIFICATION), any()))
                .thenReturn(token);
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        FlowResult result = service().verify("raw-token");

        assertThat(result.returnTo()).isEqualTo(STORE);
        assertThat(result.account()).isSameAs(account);
        assertThat(account.isEmailVerified()).isTrue();
        verify(accountRepository).save(account);
    }

    @Test
    void verifyPropagatesInvalidTokenWithoutChanges() {
        when(accountTokenService.consume(eq("bad"), eq(AccountTokenType.EMAIL_VERIFICATION), any()))
                .thenThrow(new InvalidTokenException());

        assertThatThrownBy(() -> service().verify("bad"))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("El enlace no es válido o ya fue usado.");
        verifyNoInteractions(accountRepository);
    }

    @Test
    void verifyPropagatesExpiredTokenWithoutChanges() {
        when(accountTokenService.consume(eq("expired"), eq(AccountTokenType.EMAIL_VERIFICATION), any()))
                .thenThrow(new ExpiredTokenException());

        assertThatThrownBy(() -> service().verify("expired"))
                .isInstanceOf(ExpiredTokenException.class)
                .hasMessage("El enlace expiró. Solicitá uno nuevo.");
        verifyNoInteractions(accountRepository);
    }

    @Test
    void resendRejectsInvalidEmailOrReturnToWithoutEffects() {
        assertThatThrownBy(() -> service().resend("not-an-email", STORE))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("Ingresá un email válido.");
        assertThatThrownBy(() -> service().resend("ada@example.com", "http://evil.example"))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El destino de retorno no es válido.");

        verifyNoInteractions(accountTokenService, accountRepository, emailLinkBuilder, emailOutboxWriter);
    }

    @Test
    void resendIsNeutralForUnknownOrVerifiedAccounts() {
        when(accountRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        Account verified = Account.openManual(
                "verified@example.com", "hash", "Ada", "Lovelace", null, NOW);
        verified.verifyEmail(NOW);
        when(accountRepository.findByEmail("verified@example.com")).thenReturn(Optional.of(verified));

        service().resend(" missing@example.com ", STORE);
        service().resend(" Verified@Example.COM ", STORE);

        verify(accountTokenService, never()).issue(any(), any(), any(), any());
        verify(emailLinkBuilder, never()).verifyEmail(any(), any());
        verify(emailOutboxWriter, never()).enqueue(any(), any(), any(), any());
        verify(accountRepository, never()).save(any());
    }

    @Test
    void resendForUnverifiedAccountIssuesNewTokenAndEnqueuesVerificationEmail() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));
        when(accountTokenService.issue(eq(account.getId()), eq(AccountTokenType.EMAIL_VERIFICATION),
                eq(STORE), any()))
                .thenReturn("raw-token");
        when(emailLinkBuilder.verifyEmail(STORE, "raw-token"))
                .thenReturn("http://store.example.test/auth/verify-email?token=raw-token");

        service().resend("  Ada@Example.COM ", STORE);

        verify(accountTokenService).issue(eq(account.getId()), eq(AccountTokenType.EMAIL_VERIFICATION),
                eq(STORE), any());
        ArgumentCaptor<AccountEmailVariables> variables = ArgumentCaptor.forClass(AccountEmailVariables.class);
        verify(emailOutboxWriter).enqueue(
                eq(EmailTemplate.ACCOUNT_VERIFICATION), eq("ada@example.com"), variables.capture(), any());
        assertThat(variables.getValue().actionUrl())
                .isEqualTo("http://store.example.test/auth/verify-email?token=raw-token");
        assertThat(variables.getValue().expiresInMinutes()).isEqualTo(15);
        assertThat(variables.getValue().recipientName()).isEqualTo("Ada Lovelace");
        verify(accountRepository, never()).save(any());
    }

    @Test
    void resendPropagatesOutboxUnavailableException() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));
        when(accountTokenService.issue(any(), any(), any(), any())).thenReturn("raw-token");
        when(emailLinkBuilder.verifyEmail(any(), any()))
                .thenReturn("http://store.example.test/auth/verify-email?token=raw-token");
        doThrow(new OutboxUnavailableException(new RuntimeException("down")))
                .when(emailOutboxWriter).enqueue(any(), any(), any(), any());

        assertThatThrownBy(() -> service().resend("ada@example.com", STORE))
                .isInstanceOf(OutboxUnavailableException.class);
    }
}
