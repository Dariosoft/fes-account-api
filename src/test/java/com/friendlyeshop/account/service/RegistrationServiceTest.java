package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.auth.password.PasswordPolicy;
import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.exception.EmailAlreadyExistsException;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.messaging.outbox.EmailOutboxWriter;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.out.ReturnToResponse;
import com.friendlyeshop.account.model.dto.request.RegisterRequest;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.AccountDataValidator;
import com.friendlyeshop.account.validation.EmailNormalizer;
import com.friendlyeshop.account.validation.ReturnToValidator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {
    private static final String STORE = "http://store.example.test";

    private static final String ACTION_URL = "http://store.example.test/auth/verify-email?token=raw-token";

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AccountTokenService accountTokenService;

    @Mock
    private EmailLinkBuilder emailLinkBuilder;

    @Mock
    private EmailOutboxWriter emailOutboxWriter;

    private RegistrationService service() {
        AuthProperties properties = new AuthProperties();
        properties.setGoogleClientId("id");
        properties.setGoogleClientSecret("secret");
        properties.setSessionCookieDomain(".example.test");
        properties.setBrowserOrigins(List.of(STORE));
        properties.setPublicApiBaseUrl("http://api.example.test");
        return new RegistrationService(
                accountRepository,
                passwordEncoder,
                accountTokenService,
                emailLinkBuilder,
                emailOutboxWriter,
                new AccountDataValidator(new EmailNormalizer()),
                new PasswordPolicy(),
                new ReturnToValidator(properties));
    }

    @Test
    void registersUnverifiedManualAccountEnqueuesVerificationAndReturnsReturnTo() {
        when(accountRepository.existsByEmail("ada@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("bcrypt-hash");
        when(accountRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(accountTokenService.issue(any(), eq(AccountTokenType.EMAIL_VERIFICATION), eq(STORE), any()))
                .thenReturn("raw-token");
        when(emailLinkBuilder.verifyEmail(STORE, "raw-token")).thenReturn(ACTION_URL);

        ReturnToResponse response = service().register(new RegisterRequest(
                "  Ada@Example.COM ", "password123", " Ada ", " Lovelace ", " +54 11 ", STORE));

        assertThat(response.returnTo()).isEqualTo(STORE);
        ArgumentCaptor<Account> savedAccount = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(savedAccount.capture());
        Account account = savedAccount.getValue();
        assertThat(account.getEmail()).isEqualTo("ada@example.com");
        assertThat(account.getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(account.getFirstName()).isEqualTo("Ada");
        assertThat(account.getLastName()).isEqualTo("Lovelace");
        assertThat(account.getPhone()).isEqualTo("+54 11");
        assertThat(account.isEmailVerified()).isFalse();
        assertThat(account.getGoogleSub()).isNull();
        verify(accountTokenService).issue(
                eq(account.getId()), eq(AccountTokenType.EMAIL_VERIFICATION), eq(STORE), any());
        ArgumentCaptor<AccountEmailVariables> variables = ArgumentCaptor.forClass(AccountEmailVariables.class);
        verify(emailOutboxWriter).enqueue(
                eq(EmailTemplate.ACCOUNT_VERIFICATION), eq("ada@example.com"), variables.capture(), any());
        assertThat(variables.getValue().actionUrl()).isEqualTo(ACTION_URL);
        assertThat(variables.getValue().expiresInMinutes()).isEqualTo(15);
        assertThat(variables.getValue().recipientName()).isEqualTo("Ada Lovelace");
    }

    @Test
    void rejectsManualOrGoogleEmailDuplicateWithoutSavingOrEnqueueing() {
        when(accountRepository.existsByEmail("manual@example.com")).thenReturn(true);
        when(accountRepository.existsByEmail("google@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service().register(validRequest("manual@example.com")))
                .isInstanceOf(EmailAlreadyExistsException.class)
                .hasMessage("Ya existe una cuenta con ese email.");
        assertThatThrownBy(() -> service().register(validRequest("google@example.com")))
                .isInstanceOf(EmailAlreadyExistsException.class);

        verify(accountRepository, never()).save(any());
        verify(accountTokenService, never()).issue(any(), any(), any(), any());
        verify(emailOutboxWriter, never()).enqueue(any(), any(), any(), any());
    }

    @Test
    void rejectsInvalidDataPasswordOrReturnToWithoutEffects() {
        assertThatThrownBy(() -> service().register(new RegisterRequest(
                "not-an-email", "password123", "Ada", "Lovelace", null, STORE)))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("Ingresá un email válido.");
        assertThatThrownBy(() -> service().register(new RegisterRequest(
                "ada@example.com", "password123", " ", "Lovelace", null, STORE)))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El nombre debe tener entre 1 y 80 caracteres.");
        assertThatThrownBy(() -> service().register(new RegisterRequest(
                "ada@example.com", "password123", "Ada", "Lovelace", "bad#phone", STORE)))
                .isInstanceOf(InvalidAccountRequestException.class);
        assertThatThrownBy(() -> service().register(new RegisterRequest(
                "ada@example.com", "short", "Ada", "Lovelace", null, STORE)))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("La contraseña debe tener entre 8 y 128 caracteres.");
        assertThatThrownBy(() -> service().register(new RegisterRequest(
                "ada@example.com", "password123", "Ada", "Lovelace", null, "http://evil.example")))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El destino de retorno no es válido.");

        verifyNoInteractions(accountRepository, passwordEncoder, accountTokenService, emailLinkBuilder,
                emailOutboxWriter);
    }

    @Test
    void propagatesOutboxUnavailableExceptionWithoutOpeningASession() {
        when(accountRepository.existsByEmail("ada@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("bcrypt-hash");
        when(accountRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(accountTokenService.issue(any(), any(), any(), any()))
                .thenReturn("raw-token");
        when(emailLinkBuilder.verifyEmail(anyString(), anyString())).thenReturn(ACTION_URL);
        doThrow(new OutboxUnavailableException(new RuntimeException("database down")))
                .when(emailOutboxWriter).enqueue(any(), anyString(), any(), any());

        assertThatThrownBy(() -> service().register(validRequest("ada@example.com")))
                .isInstanceOf(OutboxUnavailableException.class)
                .hasMessage("No se pudo registrar la solicitud de correo. Intentá nuevamente.");
    }

    private static RegisterRequest validRequest(String email) {
        return new RegisterRequest(email, "password123", "Ada", "Lovelace", null, STORE);
    }
}
