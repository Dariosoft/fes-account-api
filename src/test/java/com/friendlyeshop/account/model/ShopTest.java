package com.friendlyeshop.account.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopThemeDetails;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShopTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final ShopThemeDetails THEME = new ShopThemeDetails(
            "#111111", "#222222", "#333333", "#444444", "#555555");

    @Test
    void openTrimsNameAndDescription() {
        Shop shop = Shop.open(
                ACCOUNT_ID, new ShopDetails("  Tienda de Ada  ", "  Cosas bonitas  ", THEME, null, false), NOW);

        assertThat(shop.getName()).isEqualTo("Tienda de Ada");
        assertThat(shop.getDescription()).isEqualTo("Cosas bonitas");
        assertThat(shop.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(shop.getCreatedAt()).isEqualTo(NOW);
        assertThat(shop.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void openAppliesThemeColors() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", null, THEME, null, false), NOW);

        assertThat(shop.getHeaderBackground()).isEqualTo("#111111");
        assertThat(shop.getHeaderBorder()).isEqualTo("#222222");
        assertThat(shop.getPrimaryColor()).isEqualTo("#333333");
        assertThat(shop.getAccentColor()).isEqualTo("#444444");
        assertThat(shop.getComponentBorder()).isEqualTo("#555555");
    }

    @Test
    void newShopWithoutThemeKeepsColorsUnset() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", null), NOW);

        assertThat(shop.getHeaderBackground()).isNull();
        assertThat(shop.getHeaderBorder()).isNull();
        assertThat(shop.getPrimaryColor()).isNull();
        assertThat(shop.getAccentColor()).isNull();
        assertThat(shop.getComponentBorder()).isNull();
    }

    @Test
    void exposesDefaultColorValues() {
        assertThat(Shop.DEFAULT_HEADER_BACKGROUND).isEqualTo("#f8f6f3");
        assertThat(Shop.DEFAULT_HEADER_BORDER).isEqualTo("#3f3a35");
        assertThat(Shop.DEFAULT_PRIMARY).isEqualTo("#5b544e");
        assertThat(Shop.DEFAULT_ACCENT).isEqualTo("#bd7228");
        assertThat(Shop.DEFAULT_COMPONENT_BORDER).isEqualTo("#d9d3cd");
        assertThat(Shop.HEX_COLOR_PATTERN).isEqualTo("^#[0-9a-fA-F]{6}$");
    }

    @Test
    void acceptsNameWithOneAndEightyCharacters() {
        Shop single = Shop.open(ACCOUNT_ID, new ShopDetails("a", null), NOW);
        Shop max = Shop.open(ACCOUNT_ID, new ShopDetails("a".repeat(Shop.NAME_MAX_LENGTH), null), NOW);

        assertThat(single.getName()).hasSize(1);
        assertThat(max.getName()).hasSize(Shop.NAME_MAX_LENGTH);
    }

    @Test
    void rejectsMissingBlankOrTooLongName() {
        assertThatThrownBy(() -> Shop.open(ACCOUNT_ID, new ShopDetails(null, null), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Shop.open(ACCOUNT_ID, new ShopDetails("   ", null), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Shop.open(
                        ACCOUNT_ID, new ShopDetails("a".repeat(Shop.NAME_MAX_LENGTH + 1), null), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mapsMissingBlankDescriptionToNull() {
        assertThat(Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", null), NOW).getDescription()).isNull();
        assertThat(Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", "   "), NOW).getDescription()).isNull();
    }

    @Test
    void acceptsLongDescriptions() {
        String description = "d".repeat(5000);

        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", description), NOW);

        assertThat(shop.getDescription()).hasSize(description.length());
    }

    @Test
    void updateDetailsReplacesDataThemeAndTimestamp() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", "Vieja"), NOW);
        ShopThemeDetails newTheme = new ShopThemeDetails(
                "#aaaaaa", "#bbbbbb", "#cccccc", "#dddddd", "#eeeeee");

        shop.updateDetails(
                new ShopDetails("  Nueva tienda  ", "  Nueva descripción  ", newTheme, null, false),
                NOW.plusSeconds(60));

        assertThat(shop.getName()).isEqualTo("Nueva tienda");
        assertThat(shop.getDescription()).isEqualTo("Nueva descripción");
        assertThat(shop.getHeaderBackground()).isEqualTo("#aaaaaa");
        assertThat(shop.getPrimaryColor()).isEqualTo("#cccccc");
        assertThat(shop.getCreatedAt()).isEqualTo(NOW);
        assertThat(shop.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void assignsClearsAndReportsLogo() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", null), NOW);
        assertThat(shop.hasLogo()).isFalse();

        shop.assignLogo("shops/123/logo");

        assertThat(shop.hasLogo()).isTrue();
        assertThat(shop.getLogoObjectKey()).isEqualTo("shops/123/logo");

        shop.clearLogo();

        assertThat(shop.hasLogo()).isFalse();
        assertThat(shop.getLogoObjectKey()).isNull();
    }
}
