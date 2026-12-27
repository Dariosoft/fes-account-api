package com.friendlyeshop.account.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.config.AuthConfig;
import com.friendlyeshop.account.config.CorsConfig;
import com.friendlyeshop.account.exception.ExpiredTokenException;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.exception.InvalidTokenException;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.http.cookie.SessionCookieWriter;
import com.friendlyeshop.account.service.EmailVerificationService;
import com.friendlyeshop.account.service.FlowResult;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = EmailVerificationController.class)
@Import({AuthConfig.class, CorsConfig.class, SessionCookieWriter.class})
class EmailVerificationControllerTest {
    private static final String STORE = "http://store.example.test";

    private static final UUID SESSION_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmailVerificationService emailVerificationService;

    @Test
    void verifyReturns200WithSessionCookieAndReturnTo() throws Exception {
        when(emailVerificationService.verify("valid-token"))
                .thenReturn(new FlowResult(STORE, SESSION_ID));

        mockMvc.perform(post("/accounts/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"valid-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.return_to").value(STORE))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString("fes_session=")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString(SESSION_ID.toString())));
    }

    @Test
    void verifyReturns400InvalidTokenWithoutCookie() throws Exception {
        when(emailVerificationService.verify("bad-token")).thenThrow(new InvalidTokenException());

        mockMvc.perform(post("/accounts/verify-email")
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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("OUTBOX_UNAVAILABLE"))
                .andExpect(jsonPath("$.message")
                        .value("No se pudo registrar la solicitud de correo. Intentá nuevamente."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }
}
