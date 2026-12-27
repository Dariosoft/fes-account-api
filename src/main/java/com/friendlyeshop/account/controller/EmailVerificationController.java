package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.http.cookie.SessionCookieWriter;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.dto.out.ReturnToResponse;
import com.friendlyeshop.account.model.dto.request.ResendVerificationRequest;
import com.friendlyeshop.account.model.dto.request.VerifyEmailRequest;
import com.friendlyeshop.account.service.EmailVerificationService;
import com.friendlyeshop.account.service.FlowResult;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/verify-email")
public class EmailVerificationController {
    private final EmailVerificationService emailVerificationService;

    private final SessionCookieWriter sessionCookieWriter;

    public EmailVerificationController(
            EmailVerificationService emailVerificationService,
            SessionCookieWriter sessionCookieWriter) {
        this.emailVerificationService = emailVerificationService;
        this.sessionCookieWriter = sessionCookieWriter;
    }

    @PostMapping
    public ResponseEntity<ReturnToResponse> verify(@Valid @RequestBody VerifyEmailRequest request) {
        FlowResult result = emailVerificationService.verify(request.token());
        String cookie = sessionCookieWriter
                .write(result.sessionId(), Duration.ofDays(Session.DEFAULT_TTL_DAYS))
                .toString();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie)
                .body(ReturnToResponse.from(result.returnTo()));
    }

    @PostMapping("/resend")
    public ResponseEntity<Void> resend(@Valid @RequestBody ResendVerificationRequest request) {
        emailVerificationService.resend(request.email(), request.returnTo());
        return ResponseEntity.accepted().build();
    }
}
