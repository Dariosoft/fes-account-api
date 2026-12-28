package com.friendlyeshop.account.security;

import static org.assertj.core.api.Assertions.assertThat;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.web.csrf.MissingCsrfTokenException;

class AccountSecurityHandlersTest {
    @Test
    void entryPointWritesJson401() throws Exception {
        AccountAuthenticationEntryPoint entryPoint = new AccountAuthenticationEntryPoint(new JsonMapper());
        MockHttpServletResponse response = new MockHttpServletResponse();

        entryPoint.commence(
                new MockHttpServletRequest(), response, new BadCredentialsException("missing"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).contains("\"error\":\"AUTH_REQUIRED\"")
                .contains("\"message\":\"Necesitás iniciar sesión para administrar tu tienda.\"");
    }

    @Test
    void accessDeniedHandlerMapsCsrfExceptionToCsrfInvalid() throws Exception {
        AccountAccessDeniedHandler handler = new AccountAccessDeniedHandler(new JsonMapper());
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.handle(
                new MockHttpServletRequest(),
                response,
                new MissingCsrfTokenException("bad"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"error\":\"CSRF_INVALID\"")
                .contains("La solicitud no es válida. Recargá la página e intentá de nuevo.");
    }

    @Test
    void accessDeniedHandlerMapsOtherAccessDeniedToForbidden() throws Exception {
        AccountAccessDeniedHandler handler = new AccountAccessDeniedHandler(new JsonMapper());
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.handle(new MockHttpServletRequest(), response, new AccessDeniedException("denied"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"error\":\"FORBIDDEN\"")
                .contains("No tenés permiso para realizar esta acción.");
    }
}
