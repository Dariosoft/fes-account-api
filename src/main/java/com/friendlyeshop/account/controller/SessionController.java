package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.model.dto.out.SessionResponse;
import com.friendlyeshop.account.security.AccountUserDetails;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SessionController {
    @GetMapping("/session")
    public SessionResponse session(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AccountUserDetails principal) {
            return SessionResponse.authenticated(
                    principal.getAccountId(), principal.getEmail(), principal.getName());
        }
        return SessionResponse.anonymous();
    }
}
