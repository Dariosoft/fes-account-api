package com.friendlyeshop.account.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.exception.InvalidShopRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ShopSlugValidatorTest {
    private static final String INVALID_FORMAT_MESSAGE =
            "El slug solo puede tener minúsculas, números y guiones simples de hasta 80 caracteres.";

    private static final String RESERVED_MESSAGE = "Ese slug está reservado. Elegí otro.";

    private final ShopSlugValidator validator = new ShopSlugValidator();

    @Test
    void acceptsOneCharacterAndEightyCharacterSlugs() {
        assertThatCode(() -> validator.validate("a")).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate("a".repeat(80))).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate("tienda-de-ada")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "MiTienda", "café", "mi tienda", "-tienda", "tienda-", "tienda--doble"
    })
    void rejectsInvalidFormatWithFormatMessage(String slug) {
        assertThatThrownBy(() -> validator.validate(slug))
                .isInstanceOfSatisfying(InvalidShopRequestException.class, exception ->
                        assertThat(exception.getMessage()).isEqualTo(INVALID_FORMAT_MESSAGE));
    }

    @Test
    void rejectsTooLongSlugWithFormatMessage() {
        assertThatThrownBy(() -> validator.validate("a".repeat(81)))
                .isInstanceOfSatisfying(InvalidShopRequestException.class, exception ->
                        assertThat(exception.getMessage()).isEqualTo(INVALID_FORMAT_MESSAGE));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "admin", "api", "accounts", "account", "session", "login", "logout",
        "shop", "shops", "by-account", "image", "panel", "storefront", "seller",
        "catalog", "products", "orders", "cart", "checkout", "search"
    })
    void rejectsReservedSlugsWithReservedMessage(String slug) {
        assertThat(validator.isReserved(slug)).isTrue();
        assertThatThrownBy(() -> validator.validate(slug))
                .isInstanceOfSatisfying(InvalidShopRequestException.class, exception ->
                        assertThat(exception.getMessage()).isEqualTo(RESERVED_MESSAGE));
    }
}
