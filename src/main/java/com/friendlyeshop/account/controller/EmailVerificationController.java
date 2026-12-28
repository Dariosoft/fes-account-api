package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.model.dto.out.ReturnToResponse;
import com.friendlyeshop.account.model.dto.request.ResendVerificationRequest;
import com.friendlyeshop.account.model.dto.request.VerifyEmailRequest;
import com.friendlyeshop.account.security.AuthenticationSessionService;
import com.friendlyeshop.account.service.EmailVerificationService;
import com.friendlyeshop.account.service.FlowResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/verify-email")
public class EmailVerificationController {
    private final EmailVerificationService emailVerificationService;

    private final AuthenticationSessionService authenticationSessionService;

    public EmailVerificationController(
            EmailVerificationService emailVerificationService,
            AuthenticationSessionService authenticationSessionService) {
        this.emailVerificationService = emailVerificationService;
        this.authenticationSessionService = authenticationSessionService;
    }

    @PostMapping
    public ResponseEntity<ReturnToResponse> verify(
            @Valid @RequestBody VerifyEmailRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        FlowResult result = emailVerificationService.verify(request.token());
        authenticationSessionService.open(httpRequest, httpResponse, result.account());
        return ResponseEntity.ok(ReturnToResponse.from(result.returnTo()));
    }

    @PostMapping("/resend")
    public ResponseEntity<Void> resend(@Valid @RequestBody ResendVerificationRequest request) {
        emailVerificationService.resend(request.email(), request.returnTo());
        return ResponseEntity.accepted().build();
    }
}
