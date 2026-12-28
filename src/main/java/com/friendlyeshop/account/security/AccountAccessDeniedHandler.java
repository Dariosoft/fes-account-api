package com.friendlyeshop.account.security;

import tools.jackson.databind.ObjectMapper;
import com.friendlyeshop.account.model.dto.out.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;

@Component
public class AccountAccessDeniedHandler implements AccessDeniedHandler {
    static final String CSRF_INVALID = "CSRF_INVALID";

    static final String CSRF_INVALID_MESSAGE =
            "La solicitud no es válida. Recargá la página e intentá de nuevo.";

    static final String FORBIDDEN = "FORBIDDEN";

    static final String FORBIDDEN_MESSAGE = "No tenés permiso para realizar esta acción.";

    private final ObjectMapper objectMapper;

    public AccountAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException exception) throws IOException {
        ErrorResponse body = exception instanceof CsrfException
                ? ErrorResponse.from(CSRF_INVALID, CSRF_INVALID_MESSAGE)
                : ErrorResponse.from(FORBIDDEN, FORBIDDEN_MESSAGE);
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), body);
    }
}
