package com.friendlyeshop.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.config.AuthConfig;
import com.friendlyeshop.account.config.CorsConfig;
import com.friendlyeshop.account.exception.EmailAlreadyExistsException;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.model.dto.out.ReturnToResponse;
import com.friendlyeshop.account.service.RegistrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = RegistrationController.class)
@Import({AuthConfig.class, CorsConfig.class})
class RegistrationControllerTest {
    private static final String BODY = """
            {"email":"ada@example.com","password":"password123","firstName":"Ada",
             "lastName":"Lovelace","phone":"+54 11","return_to":"http://store.example.test"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RegistrationService registrationService;

    @Test
    void registerReturns201WithReturnToAndNoSessionCookie() throws Exception {
        when(registrationService.register(any()))
                .thenReturn(ReturnToResponse.from("http://store.example.test"));

        mockMvc.perform(post("/accounts/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.return_to").value("http://store.example.test"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void registerReturns400ValidationErrorWithoutCookie() throws Exception {
        when(registrationService.register(any()))
                .thenThrow(new InvalidAccountRequestException("Ingresá un email válido."));

        mockMvc.perform(post("/accounts/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Ingresá un email válido."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void registerReturns409WhenEmailAlreadyExists() throws Exception {
        when(registrationService.register(any())).thenThrow(new EmailAlreadyExistsException());

        mockMvc.perform(post("/accounts/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("EMAIL_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.message").value("Ya existe una cuenta con ese email."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void registerReturns503WhenOutboxIsUnavailable() throws Exception {
        when(registrationService.register(any()))
                .thenThrow(new OutboxUnavailableException(new RuntimeException("down")));

        mockMvc.perform(post("/accounts/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("OUTBOX_UNAVAILABLE"))
                .andExpect(jsonPath("$.message")
                        .value("No se pudo registrar la solicitud de correo. Intentá nuevamente."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }
}
