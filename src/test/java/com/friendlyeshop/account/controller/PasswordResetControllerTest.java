package com.friendlyeshop.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.security.AccountUserDetailsService;
import com.friendlyeshop.account.security.AuthenticationSessionService;
import com.friendlyeshop.account.service.GoogleLoginService;
import com.friendlyeshop.account.testsupport.SecurityWebTestConfig;
import com.friendlyeshop.account.exception.AccountNotFoundException;
import com.friendlyeshop.account.exception.ExpiredTokenException;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.exception.InvalidTokenException;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.service.FlowResult;
import com.friendlyeshop.account.service.PasswordResetService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PasswordResetController.class)
@Import(SecurityWebTestConfig.class)
class PasswordResetControllerTest {
    private static final String STORE = "http://store.example.test";

    private static final String FORGOT_BODY =
            "{\"email\":\"ada@example.com\",\"return_to\":\"" + STORE + "\"}";

    private static final String RESET_BODY = "{\"token\":\"valid-token\",\"password\":\"password123\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PasswordResetService passwordResetService;

    @MockitoBean
    private AuthenticationSessionService authenticationSessionService;

    @MockitoBean
    private AccountUserDetailsService accountUserDetailsService;

    @MockitoBean
    private GoogleLoginService googleLoginService;

    @Test
    void forgotReturns202WithEmptyBodyAndNoCookie() throws Exception {
        doNothing().when(passwordResetService).forgot("ada@example.com", STORE);

        mockMvc.perform(post("/accounts/password/forgot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FORGOT_BODY))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        verify(passwordResetService).forgot("ada@example.com", STORE);
    }

    @Test
    void forgotReturns400ValidationErrorWithoutCookie() throws Exception {
        doThrow(new InvalidAccountRequestException("Ingresá un email válido."))
                .when(passwordResetService).forgot(anyString(), anyString());

        mockMvc.perform(post("/accounts/password/forgot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FORGOT_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Ingresá un email válido."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void forgotReturns404WhenAccountDoesNotExist() throws Exception {
        doThrow(new AccountNotFoundException())
                .when(passwordResetService).forgot(anyString(), anyString());

        mockMvc.perform(post("/accounts/password/forgot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FORGOT_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No existe una cuenta con ese email."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void forgotReturns503WhenOutboxIsUnavailable() throws Exception {
        doThrow(new OutboxUnavailableException(new RuntimeException("down")))
                .when(passwordResetService).forgot(anyString(), anyString());

        mockMvc.perform(post("/accounts/password/forgot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FORGOT_BODY))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("OUTBOX_UNAVAILABLE"))
                .andExpect(jsonPath("$.message")
                        .value("No se pudo registrar la solicitud de correo. Intentá nuevamente."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void resetReturns200WithReturnToAndOpensSession() throws Exception {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, Instant.now());
        when(passwordResetService.reset("valid-token", "password123"))
                .thenReturn(new FlowResult(STORE, account));

        mockMvc.perform(post("/accounts/password/reset")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RESET_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.return_to").value(STORE));
        verify(authenticationSessionService).open(any(), any(), eq(account));
    }

    @Test
    void resetReturns400ValidationErrorWithoutCookie() throws Exception {
        when(passwordResetService.reset("valid-token", "password123"))
                .thenThrow(new InvalidAccountRequestException("La contraseña debe tener entre 8 y 128 caracteres."));

        mockMvc.perform(post("/accounts/password/reset")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RESET_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("La contraseña debe tener entre 8 y 128 caracteres."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void resetReturns400ForInvalidAndExpiredTokenWithoutCookie() throws Exception {
        when(passwordResetService.reset("valid-token", "password123")).thenThrow(new InvalidTokenException());

        mockMvc.perform(post("/accounts/password/reset")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RESET_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_TOKEN"))
                .andExpect(jsonPath("$.message").value("El enlace no es válido o ya fue usado."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        doThrow(new ExpiredTokenException()).when(passwordResetService).reset("valid-token", "password123");

        mockMvc.perform(post("/accounts/password/reset")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RESET_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("EXPIRED_TOKEN"))
                .andExpect(jsonPath("$.message").value("El enlace expiró. Solicitá uno nuevo."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }
}
