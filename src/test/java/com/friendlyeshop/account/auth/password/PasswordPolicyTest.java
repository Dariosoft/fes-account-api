package com.friendlyeshop.account.auth.password;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.exception.InvalidAccountRequestException;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {
    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void acceptsPasswordsBetweenEightAndOneHundredTwentyEightCharactersWithoutComplexity() {
        assertThatCode(() -> policy.validate("abcdefgh")).doesNotThrowAnyException();
        assertThatCode(() -> policy.validate("a".repeat(128))).doesNotThrowAnyException();
    }

    @Test
    void rejectsPasswordsOutsideTheAllowedLength() {
        assertThatThrownBy(() -> policy.validate("a".repeat(7)))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("La contraseña debe tener entre 8 y 128 caracteres.");
        assertThatThrownBy(() -> policy.validate("a".repeat(129)))
                .isInstanceOf(InvalidAccountRequestException.class)
                .hasMessage("La contraseña debe tener entre 8 y 128 caracteres.");
    }

    @Test
    void rejectsNullPassword() {
        assertThatThrownBy(() -> policy.validate(null))
                .isInstanceOf(InvalidAccountRequestException.class);
    }
}
