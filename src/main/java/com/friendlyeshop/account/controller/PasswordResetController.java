package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.http.cookie.SessionCookieWriter;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.dto.out.ReturnToResponse;
import com.friendlyeshop.account.model.dto.request.ForgotPasswordRequest;
import com.friendlyeshop.account.model.dto.request.ResetPasswordRequest;
import com.friendlyeshop.account.service.FlowResult;
import com.friendlyeshop.account.service.PasswordResetService;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/password")
public class PasswordResetController {
    private final PasswordResetService passwordResetService;

    private final SessionCookieWriter sessionCookieWriter;

    public PasswordResetController(
            PasswordResetService passwordResetService, SessionCookieWriter sessionCookieWriter) {
        this.passwordResetService = passwordResetService;
        this.sessionCookieWriter = sessionCookieWriter;
    }

    @PostMapping("/forgot")
    public ResponseEntity<Void> forgot(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.forgot(request.email(), request.returnTo());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/reset")
    public ResponseEntity<ReturnToResponse> reset(@Valid @RequestBody ResetPasswordRequest request) {
        FlowResult result = passwordResetService.reset(request.token(), request.password());
        String cookie = sessionCookieWriter
                .write(result.sessionId(), Duration.ofDays(Session.DEFAULT_TTL_DAYS))
                .toString();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie)
                .body(ReturnToResponse.from(result.returnTo()));
    }
}
