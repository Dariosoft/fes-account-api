package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import com.friendlyeshop.account.validation.ReturnToValidator;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmailLinkBuilderTest {
    private final EmailLinkBuilder builder = new EmailLinkBuilder(new ReturnToValidator(properties()));

    @Test
    void verifyEmailLinkUsesOnlyTheAllowedOriginAndEncodesTheToken() {
        String link = builder.verifyEmail(
                "http://store.example.test/catalog?theme=dark#top", "abc+/= token");

        assertThat(link).isEqualTo(
                "http://store.example.test/auth/verify-email?token=abc%2B%2F%3D%20token");
    }

    @Test
    void resetPasswordLinkUsesOnlyTheAllowedOrigin() {
        String link = builder.resetPassword("http://panel.example.test/dashboard", "raw-token_123");

        assertThat(link).isEqualTo(
                "http://panel.example.test/auth/reset-password?token=raw-token_123");
    }

    @Test
    void rejectsReturnToOutsideConfiguredOrigins() {
        assertThatThrownBy(() -> builder.verifyEmail("http://evil.example", "token"))
                .isInstanceOf(InvalidAccountRequestException.class);
    }

    private static AuthProperties properties() {
        AuthProperties properties = new AuthProperties();
        properties.setGoogleClientId("id");
        properties.setGoogleClientSecret("secret");
        properties.setSessionCookieDomain(".example.test");
        properties.setBrowserOrigins(List.of("http://store.example.test", "http://panel.example.test"));
        properties.setPublicApiBaseUrl("http://api.example.test");
        return properties;
    }
}
