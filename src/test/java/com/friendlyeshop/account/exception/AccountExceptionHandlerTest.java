package com.friendlyeshop.account.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class AccountExceptionHandlerTest {
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void mapsEmailAlreadyExistsTo409() throws Exception {
        mockMvc.perform(get("/probe/email-exists"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("EMAIL_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.message").value("Ya existe una cuenta con ese email."));
    }

    @Test
    void mapsInvalidAccountRequestTo400ValidationError() throws Exception {
        mockMvc.perform(get("/probe/invalid-account"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Ingresá un email válido."));
    }

    @Test
    void mapsInvalidCredentialsTo401() throws Exception {
        mockMvc.perform(get("/probe/invalid-credentials"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("El email o la contraseña no son correctos."));
    }

    @Test
    void mapsEmailNotVerifiedTo403() throws Exception {
        mockMvc.perform(get("/probe/email-not-verified"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("EMAIL_NOT_VERIFIED"))
                .andExpect(jsonPath("$.message").value("Debés verificar tu email antes de iniciar sesión."));
    }

    @Test
    void mapsInvalidTokenTo400() throws Exception {
        mockMvc.perform(get("/probe/invalid-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_TOKEN"))
                .andExpect(jsonPath("$.message").value("El enlace no es válido o ya fue usado."));
    }

    @Test
    void mapsExpiredTokenTo400() throws Exception {
        mockMvc.perform(get("/probe/expired-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("EXPIRED_TOKEN"))
                .andExpect(jsonPath("$.message").value("El enlace expiró. Solicitá uno nuevo."));
    }

    @Test
    void mapsAccountNotFoundTo404() throws Exception {
        mockMvc.perform(get("/probe/account-not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No existe una cuenta con ese email."));
    }

    @Test
    void mapsOutboxUnavailableTo503() throws Exception {
        mockMvc.perform(get("/probe/outbox-unavailable"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("OUTBOX_UNAVAILABLE"))
                .andExpect(jsonPath("$.message")
                        .value("No se pudo registrar la solicitud de correo. Intentá nuevamente."));
    }

    @RestController
    public static class ProbeController {
        @GetMapping("/probe/email-exists")
        public void emailExists() {
            throw new EmailAlreadyExistsException();
        }

        @GetMapping("/probe/invalid-account")
        public void invalidAccount() {
            throw new InvalidAccountRequestException("Ingresá un email válido.");
        }

        @GetMapping("/probe/invalid-credentials")
        public void invalidCredentials() {
            throw new InvalidCredentialsException();
        }

        @GetMapping("/probe/email-not-verified")
        public void emailNotVerified() {
            throw new EmailNotVerifiedException();
        }

        @GetMapping("/probe/invalid-token")
        public void invalidToken() {
            throw new InvalidTokenException();
        }

        @GetMapping("/probe/expired-token")
        public void expiredToken() {
            throw new ExpiredTokenException();
        }

        @GetMapping("/probe/account-not-found")
        public void accountNotFound() {
            throw new AccountNotFoundException();
        }

        @GetMapping("/probe/outbox-unavailable")
        public void outboxUnavailable() {
            throw new OutboxUnavailableException(new RuntimeException("down"));
        }
    }
}
