package com.friendlyeshop.account.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import org.junit.jupiter.api.Test;

class AccountDataValidatorTest {
    private final AccountDataValidator validator = new AccountDataValidator(new EmailNormalizer());

    @Test
    void normalizesEmailAndTrimsNameAndLastName() {
        AccountDataValidator.AccountData data = validator.validate(
                "  Ada@Example.COM ", "  Ada ", "  Lovelace  ");

        assertThat(data.email()).isEqualTo("ada@example.com");
        assertThat(data.firstName()).isEqualTo("Ada");
        assertThat(data.lastName()).isEqualTo("Lovelace");
    }

    @Test
    void acceptsNamesBetweenOneAndEightyCharacters() {
        assertThat(validator.validate("a@b.com", "A", "B").firstName()).isEqualTo("A");
        assertThat(validator.validate("a@b.com", "A".repeat(80), "B".repeat(80)).lastName())
                .isEqualTo("B".repeat(80));
    }

    @Test
    void rejectsEmptyOrTooLongNames() {
        assertThatThrownBy(() -> validator.validate("a@b.com", "   ", "B"))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El nombre debe tener entre 1 y 80 caracteres.");
        assertThatThrownBy(() -> validator.validate("a@b.com", "A".repeat(81), "B"))
                .isInstanceOf(InvalidAccountRequestException.class);
        assertThatThrownBy(() -> validator.validate("a@b.com", "A", ""))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El apellido debe tener entre 1 y 80 caracteres.");
        assertThatThrownBy(() -> validator.validate("a@b.com", "A", "B".repeat(81)))
                .isInstanceOf(InvalidAccountRequestException.class);
    }

    @Test
    void rejectsInvalidEmail() {
        assertThatThrownBy(() -> validator.validate("not-an-email", "A", "B"))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("Ingresá un email válido.");
    }
}
