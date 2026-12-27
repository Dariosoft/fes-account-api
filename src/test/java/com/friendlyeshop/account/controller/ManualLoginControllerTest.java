package com.friendlyeshop.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.config.AuthConfig;
import com.friendlyeshop.account.config.CorsConfig;
import com.friendlyeshop.account.exception.EmailNotVerifiedException;
import com.friendlyeshop.account.exception.InvalidCredentialsException;
import com.friendlyeshop.account.http.cookie.SessionCookieWriter;
import com.friendlyeshop.account.model.dto.out.SessionResponse;
import com.friendlyeshop.account.service.ManualLoginService;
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

@WebMvcTest(controllers = ManualLoginController.class)
@Import({AuthConfig.class, CorsConfig.class, SessionCookieWriter.class})
class ManualLoginControllerTest {
    private static final String BODY = "{\"email\":\"ada@example.com\",\"password\":\"password123\"}";

    private static final UUID ACCOUNT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final UUID SESSION_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ManualLoginService manualLoginService;

    @Test
    void loginReturns200WithSessionCookieAndAuthenticatedResponse() throws Exception {
        when(manualLoginService.login(any())).thenReturn(new ManualLoginService.LoginResult(
                SessionResponse.authenticated(ACCOUNT_ID, "ada@example.com", "Ada Lovelace"),
                SESSION_ID));

        mockMvc.perform(post("/accounts/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString("fes_session=")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString(SESSION_ID.toString())))
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.id").value(ACCOUNT_ID.toString()))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"));
    }

    @Test
    void loginReturns401WithoutCookieForInvalidCredentials() throws Exception {
        when(manualLoginService.login(any())).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/accounts/login")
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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("EMAIL_NOT_VERIFIED"))
                .andExpect(jsonPath("$.message").value("Debés verificar tu email antes de iniciar sesión."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }
}
