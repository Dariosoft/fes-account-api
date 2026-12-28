package com.friendlyeshop.account.testsupport;

import com.friendlyeshop.account.config.AuthConfig;
import com.friendlyeshop.account.config.PasswordConfig;
import com.friendlyeshop.account.config.SecurityConfig;
import com.friendlyeshop.account.security.AccountAccessDeniedHandler;
import com.friendlyeshop.account.security.AccountAuthenticationEntryPoint;
import com.friendlyeshop.account.security.AuthenticationSessionService;
import com.friendlyeshop.account.security.GoogleAuthFailureHandler;
import com.friendlyeshop.account.security.GoogleAuthSuccessHandler;
import com.friendlyeshop.account.validation.ReturnToValidator;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration
@Import({
    AuthConfig.class,
    PasswordConfig.class,
    SecurityConfig.class,
    AuthenticationSessionService.class,
    AccountAuthenticationEntryPoint.class,
    AccountAccessDeniedHandler.class,
    GoogleAuthSuccessHandler.class,
    GoogleAuthFailureHandler.class,
    ReturnToValidator.class
})
public class SecurityWebTestConfig {
}
