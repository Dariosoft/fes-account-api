package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.model.dto.out.ReturnToResponse;
import com.friendlyeshop.account.model.dto.request.ForgotPasswordRequest;
import com.friendlyeshop.account.model.dto.request.ResetPasswordRequest;
import com.friendlyeshop.account.security.AuthenticationSessionService;
import com.friendlyeshop.account.service.FlowResult;
import com.friendlyeshop.account.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/password")
public class PasswordResetController {
    private final PasswordResetService passwordResetService;

    private final AuthenticationSessionService authenticationSessionService;

    public PasswordResetController(
            PasswordResetService passwordResetService,
            AuthenticationSessionService authenticationSessionService) {
        this.passwordResetService = passwordResetService;
        this.authenticationSessionService = authenticationSessionService;
    }

    @PostMapping("/forgot")
    public ResponseEntity<Void> forgot(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.forgot(request.email(), request.returnTo());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/reset")
    public ResponseEntity<ReturnToResponse> reset(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        FlowResult result = passwordResetService.reset(request.token(), request.password());
        authenticationSessionService.open(httpRequest, httpResponse, result.account());
        return ResponseEntity.ok(ReturnToResponse.from(result.returnTo()));
    }
}
