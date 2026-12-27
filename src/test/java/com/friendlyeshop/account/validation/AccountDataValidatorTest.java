package com.friendlyeshop.account.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import org.junit.jupiter.api.Test;

class AccountDataValidatorTest {
    private final AccountDataValidator validator = new AccountDataValidator(new EmailNormalizer());

    @Test
    void normalizesEmailAndTrimsNameLastNameAndPhone() {
        AccountDataValidator.AccountData data = validator.validate(
                "  Ada@Example.COM ", "  Ada ", "  Lovelace  ", " +54 11 (555) 123-4567 ");

        assertThat(data.email()).isEqualTo("ada@example.com");
        assertThat(data.firstName()).isEqualTo("Ada");
        assertThat(data.lastName()).isEqualTo("Lovelace");
        assertThat(data.phone()).isEqualTo("+54 11 (555) 123-4567");
    }

    @Test
    void acceptsNamesBetweenOneAndEightyCharacters() {
        assertThat(validator.validate("a@b.com", "A", "B", null).firstName()).isEqualTo("A");
        assertThat(validator.validate("a@b.com", "A".repeat(80), "B".repeat(80), null).lastName())
                .isEqualTo("B".repeat(80));
    }

    @Test
    void rejectsEmptyOrTooLongNames() {
        assertThatThrownBy(() -> validator.validate("a@b.com", "   ", "B", null))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El nombre debe tener entre 1 y 80 caracteres.");
        assertThatThrownBy(() -> validator.validate("a@b.com", "A".repeat(81), "B", null))
                .isInstanceOf(InvalidAccountRequestException.class);
        assertThatThrownBy(() -> validator.validate("a@b.com", "A", "", null))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El apellido debe tener entre 1 y 80 caracteres.");
        assertThatThrownBy(() -> validator.validate("a@b.com", "A", "B".repeat(81), null))
                .isInstanceOf(InvalidAccountRequestException.class);
    }

    @Test
    void treatsEmptyPhoneAsAbsent() {
        assertThat(validator.validate("a@b.com", "A", "B", null).phone()).isNull();
        assertThat(validator.validate("a@b.com", "A", "B", "   ").phone()).isNull();
    }

    @Test
    void acceptsPhoneWithThirtyAllowedCharactersAndRejectsThirtyOneOrInvalidCharacters() {
        assertThat(validator.validate("a@b.com", "A", "B", "1".repeat(30)).phone()).isEqualTo("1".repeat(30));
        assertThatThrownBy(() -> validator.validate("a@b.com", "A", "B", "1".repeat(31)))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("El teléfono debe tener hasta 30 caracteres y solo puede contener "
                        + "números, espacios, +, - y paréntesis.");
        assertThatThrownBy(() -> validator.validate("a@b.com", "A", "B", "123#456"))
                .isInstanceOf(InvalidAccountRequestException.class);
        assertThatThrownBy(() -> validator.validate("a@b.com", "A", "B", "abc"))
                .isInstanceOf(InvalidAccountRequestException.class);
    }

    @Test
    void rejectsInvalidEmail() {
        assertThatThrownBy(() -> validator.validate("not-an-email", "A", "B", null))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("Ingresá un email válido.");
    }
}
