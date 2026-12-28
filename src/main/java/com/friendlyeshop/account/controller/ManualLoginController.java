package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.out.SessionResponse;
import com.friendlyeshop.account.model.dto.request.LoginRequest;
import com.friendlyeshop.account.security.AuthenticationSessionService;
import com.friendlyeshop.account.service.ManualLoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/login")
public class ManualLoginController {
    private final ManualLoginService manualLoginService;

    private final AuthenticationSessionService authenticationSessionService;

    public ManualLoginController(
            ManualLoginService manualLoginService,
            AuthenticationSessionService authenticationSessionService) {
        this.manualLoginService = manualLoginService;
        this.authenticationSessionService = authenticationSessionService;
    }

    @PostMapping
    public ResponseEntity<SessionResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        Account account = manualLoginService.login(request);
        authenticationSessionService.open(httpRequest, httpResponse, account);
        return ResponseEntity.ok(SessionResponse.authenticated(
                account.getId(), account.getEmail(), account.composeName()));
    }
}
