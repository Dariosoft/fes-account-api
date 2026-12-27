package com.friendlyeshop.account.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReturnToValidatorTest {
    private final ReturnToValidator validator = new ReturnToValidator(properties());

    @Test
    void allowsExactConfiguredOriginsWithPathsAndQueries() {
        assertThat(validator.isAllowed("http://store.example.test")).isTrue();
        assertThat(validator.isAllowed("http://store.example.test/catalog?theme=dark")).isTrue();
        assertThat(validator.isAllowed("http://panel.example.test")).isTrue();
        assertThat(validator.requireAllowed("http://store.example.test/catalog"))
                .isEqualTo("http://store.example.test/catalog");
    }

    @Test
    void rejectsMissingOrDifferentSchemeHostOrPort() {
        assertThat(validator.isAllowed(null)).isFalse();
        assertThat(validator.isAllowed("  ")).isFalse();
        assertThat(validator.isAllowed("https://store.example.test")).isFalse();
        assertThat(validator.isAllowed("http://other.example.test")).isFalse();
        assertThat(validator.isAllowed("http://store.example.test:8080")).isFalse();
        assertThat(validator.isAllowed("http://store.example.test:80")).isFalse();
        assertThat(validator.isAllowed("not a url")).isFalse();
    }

    @Test
    void requireAllowedThrowsInvalidAccountRequestException() {
        assertThatThrownBy(() -> validator.requireAllowed("http://evil.example"))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El destino de retorno no es válido.");
    }

    private static AuthProperties properties() {
        AuthProperties properties = new AuthProperties();
        properties.setGoogleClientId("id");
        properties.setGoogleClientSecret("secret");
        properties.setSessionCookieDomain(".example.test");
        properties.setBrowserOrigins(List.of(
                "http://store.example.test", "http://panel.example.test/path", "http://localhost:3000"));
        properties.setPublicApiBaseUrl("http://api.example.test");
        return properties;
    }
}
