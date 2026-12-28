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
import com.friendlyeshop.account.exception.ExpiredTokenException;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.exception.InvalidTokenException;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.service.EmailVerificationService;
import com.friendlyeshop.account.service.FlowResult;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = EmailVerificationController.class)
@Import(SecurityWebTestConfig.class)
class EmailVerificationControllerTest {
    private static final String STORE = "http://store.example.test";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmailVerificationService emailVerificationService;

    @MockitoBean
    private AuthenticationSessionService authenticationSessionService;

    @MockitoBean
    private AccountUserDetailsService accountUserDetailsService;

    @MockitoBean
    private GoogleLoginService googleLoginService;

    @Test
    void verifyReturns200WithReturnToAndOpensSession() throws Exception {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, Instant.now());
        when(emailVerificationService.verify("valid-token"))
                .thenReturn(new FlowResult(STORE, account));

        mockMvc.perform(post("/accounts/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"valid-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.return_to").value(STORE));
        verify(authenticationSessionService).open(any(), any(), eq(account));
    }

    @Test
    void verifyReturns400InvalidTokenWithoutCookie() throws Exception {
        when(emailVerificationService.verify("bad-token")).thenThrow(new InvalidTokenException());

        mockMvc.perform(post("/accounts/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"bad-token\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_TOKEN"))
                .andExpect(jsonPath("$.message").value("El enlace no es válido o ya fue usado."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void verifyReturns400ExpiredTokenWithoutCookie() throws Exception {
        when(emailVerificationService.verify("expired-token")).thenThrow(new ExpiredTokenException());

        mockMvc.perform(post("/accounts/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"expired-token\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("EXPIRED_TOKEN"))
                .andExpect(jsonPath("$.message").value("El enlace expiró. Solicitá uno nuevo."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void resendReturns202WithEmptyBodyAndNoCookie() throws Exception {
        doNothing().when(emailVerificationService).resend("ada@example.com", STORE);

        mockMvc.perform(post("/accounts/verify-email/resend")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        verify(emailVerificationService).resend("ada@example.com", STORE);
    }

    @Test
    void resendReturns400ValidationErrorWithoutCookie() throws Exception {
        doThrow(new InvalidAccountRequestException("Ingresá un email válido."))
                .when(emailVerificationService).resend(anyString(), anyString());

        mockMvc.perform(post("/accounts/verify-email/resend")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bad\",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Ingresá un email válido."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void resendReturns503WhenOutboxIsUnavailable() throws Exception {
        doThrow(new OutboxUnavailableException(new RuntimeException("down")))
                .when(emailVerificationService).resend(anyString(), anyString());

        mockMvc.perform(post("/accounts/verify-email/resend")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("OUTBOX_UNAVAILABLE"))
                .andExpect(jsonPath("$.message")
                        .value("No se pudo registrar la solicitud de correo. Intentá nuevamente."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }
}
