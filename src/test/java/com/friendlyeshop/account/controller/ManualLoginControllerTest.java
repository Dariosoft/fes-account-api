package com.friendlyeshop.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.security.AccountUserDetailsService;
import com.friendlyeshop.account.security.AuthenticationSessionService;
import com.friendlyeshop.account.service.GoogleLoginService;
import com.friendlyeshop.account.testsupport.SecurityWebTestConfig;
import com.friendlyeshop.account.exception.EmailNotVerifiedException;
import com.friendlyeshop.account.exception.InvalidCredentialsException;
import com.friendlyeshop.account.service.ManualLoginService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ManualLoginController.class)
@Import(SecurityWebTestConfig.class)
class ManualLoginControllerTest {
    private static final String BODY = "{\"email\":\"ada@example.com\",\"password\":\"password123\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ManualLoginService manualLoginService;

    @MockitoBean
    private AuthenticationSessionService authenticationSessionService;

    @MockitoBean
    private AccountUserDetailsService accountUserDetailsService;

    @MockitoBean
    private GoogleLoginService googleLoginService;

    @Test
    void loginReturns200WithAuthenticatedResponseAndOpensSession() throws Exception {
        Account account = account();
        when(manualLoginService.login(any())).thenReturn(account);

        mockMvc.perform(post("/accounts/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.id").value(account.getId().toString()))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"));
        verify(authenticationSessionService).open(any(), any(), any(Account.class));
    }

    @Test
    void loginReturns401WithoutCookieForInvalidCredentials() throws Exception {
        when(manualLoginService.login(any())).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/accounts/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("El email o la contraseña no son correctos."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void loginReturns403WithoutCookieForUnverifiedAccount() throws Exception {
        when(manualLoginService.login(any())).thenThrow(new EmailNotVerifiedException());

        mockMvc.perform(post("/accounts/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("EMAIL_NOT_VERIFIED"))
                .andExpect(jsonPath("$.message").value("Debés verificar tu email antes de iniciar sesión."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    private static Account account() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, Instant.now());
        account.verifyEmail(Instant.now());
        return account;
    }
}
