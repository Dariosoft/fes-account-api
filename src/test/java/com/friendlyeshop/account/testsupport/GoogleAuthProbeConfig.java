package com.friendlyeshop.account.testsupport;

import com.friendlyeshop.account.security.GoogleAuthSuccessHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@TestConfiguration
public class GoogleAuthProbeConfig {
    @RestController
    public static class GoogleAuthProbeController {
        private final GoogleAuthSuccessHandler successHandler;

        private final SecurityContextRepository securityContextRepository;

        public GoogleAuthProbeController(
                GoogleAuthSuccessHandler successHandler, SecurityContextRepository securityContextRepository) {
            this.successHandler = successHandler;
            this.securityContextRepository = securityContextRepository;
        }

        @PostMapping("/test/google-auth-success")
        public void googleAuthSuccess(
                @RequestParam String sub,
                @RequestParam String email,
                @RequestParam String name,
                HttpServletRequest request,
                HttpServletResponse response) throws IOException {
            OAuth2User oauth2User = new DefaultOAuth2User(
                    List.of(new SimpleGrantedAuthority("ROLE_USER")),
                    Map.of("sub", sub, "email", email, "name", name),
                    "sub");
            OAuth2AuthenticationToken oauth2Authentication = new OAuth2AuthenticationToken(
                    oauth2User, oauth2User.getAuthorities(), "google");
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(oauth2Authentication);
            SecurityContextHolder.setContext(context);
            securityContextRepository.saveContext(context, request, response);
            successHandler.onAuthenticationSuccess(request, response, oauth2Authentication);
        }
    }
}
