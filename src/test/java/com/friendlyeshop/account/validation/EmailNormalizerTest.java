package com.friendlyeshop.account.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EmailNormalizerTest {
    private final EmailNormalizer normalizer = new EmailNormalizer();

    @Test
    void trimsOuterSpacesAndLowercasesWithRootLocale() {
        assertThat(normalizer.normalize("  Ada.Lovelace@Example.COM  ")).isEqualTo("ada.lovelace@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "not-an-email", "a@", "@example.com", "a@example", "a b@example.com"})
    void rejectsEmptyOrMalformedEmails(String rawEmail) {
        assertThatThrownBy(() -> normalizer.normalize(rawEmail))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("Ingresá un email válido.");
    }

    @Test
    void rejectsNullEmail() {
        assertThatThrownBy(() -> normalizer.normalize(null))
                .isInstanceOf(InvalidAccountRequestException.class);
    }
}
