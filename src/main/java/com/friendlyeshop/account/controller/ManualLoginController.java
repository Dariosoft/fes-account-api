package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.http.cookie.SessionCookieWriter;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.dto.out.SessionResponse;
import com.friendlyeshop.account.model.dto.request.LoginRequest;
import com.friendlyeshop.account.service.ManualLoginService;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/login")
public class ManualLoginController {
    private final ManualLoginService manualLoginService;

    private final SessionCookieWriter sessionCookieWriter;

    public ManualLoginController(
            ManualLoginService manualLoginService, SessionCookieWriter sessionCookieWriter) {
        this.manualLoginService = manualLoginService;
        this.sessionCookieWriter = sessionCookieWriter;
    }

    @PostMapping
    public ResponseEntity<SessionResponse> login(@Valid @RequestBody LoginRequest request) {
        ManualLoginService.LoginResult result = manualLoginService.login(request);
        String cookie = sessionCookieWriter
                .write(result.sessionId(), Duration.ofDays(Session.DEFAULT_TTL_DAYS))
                .toString();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie)
                .body(result.response());
    }
}
