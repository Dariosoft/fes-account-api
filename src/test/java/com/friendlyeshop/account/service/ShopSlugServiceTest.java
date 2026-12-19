package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.exception.InvalidShopRequestException;
import com.friendlyeshop.account.validation.ShopSlugValidator;
import org.junit.jupiter.api.Test;

class ShopSlugServiceTest {
    private final ShopSlugService service = new ShopSlugService(new ShopSlugValidator());

    @Test
    void normalizesAccentsAndSymbolsToKebabCase() {
        assertThat(service.normalizeFromName("Café & Pan")).isEqualTo("cafe-pan");
        assertThat(service.normalizeFromName("Ñandú y Té")).isEqualTo("nandu-y-te");
    }

    @Test
    void resolvesEmptyNormalizedSlugToLowercasePublicIdFallback() {
        assertThat(service.normalizeFromName("!!! ###")).isEmpty();
        assertThat(service.resolveSlug(null, "!!! ###", "aB3x")).isEqualTo("shop-ab3x");
    }

    @Test
    void resolvesReservedNormalizedNameToFallback() {
        assertThat(service.normalizeFromName("Admin")).isEqualTo("admin");
        assertThat(service.resolveSlug(null, "Admin", "Z9yX")).isEqualTo("shop-z9yx");
    }

    @Test
    void truncatesToEightyCharactersWithoutTrailingHyphen() {
        String normalized = service.normalizeFromName("a".repeat(81));
        String withBoundaryHyphen = service.normalizeFromName("a".repeat(79) + "-bbb");

        assertThat(normalized).hasSize(80).isEqualTo("a".repeat(80));
        assertThat(withBoundaryHyphen).hasSize(79).isEqualTo("a".repeat(79));
    }

    @Test
    void acceptsValidProvidedSlug() {
        assertThat(service.resolveSlug("  mi-tienda  ", "Otra", "aB3x")).isEqualTo("mi-tienda");
    }

    @Test
    void rejectsInvalidReservedProvidedSlug() {
        assertThatThrownBy(() -> service.resolveSlug("Mi Tienda", "Otra", "aB3x"))
                .isInstanceOf(InvalidShopRequestException.class);
        assertThatThrownBy(() -> service.resolveSlug("admin", "Otra", "aB3x"))
                .isInstanceOfSatisfying(InvalidShopRequestException.class, exception ->
                        assertThat(exception.getMessage()).isEqualTo("Ese slug está reservado. Elegí otro."));
    }

    @Test
    void allowsTwoShopsWithTheSameSlug() {
        String first = service.resolveSlug("repetida", "Tienda uno", "aB3x");
        String second = service.resolveSlug("repetida", "Tienda dos", "Z9yX");

        assertThat(first).isEqualTo("repetida");
        assertThat(second).isEqualTo(first);
    }
}
