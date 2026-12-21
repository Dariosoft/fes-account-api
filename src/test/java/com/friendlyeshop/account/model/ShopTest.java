package com.friendlyeshop.account.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopIdentityDetails;
import com.friendlyeshop.account.model.dto.in.ShopThemeDetails;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShopTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final ShopThemeDetails THEME = new ShopThemeDetails(
            "#111111", "#222222", "#333333", "#444444", "#555555");

    private static final ShopIdentityDetails IDENTITY = ShopIdentityDetails.from("tienda", "aB3x");

    @Test
    void openTrimsNameAndDescription() {
        Shop shop = Shop.open(
                ACCOUNT_ID, new ShopDetails("  Tienda de Ada  ", "  Cosas bonitas  ", THEME, null, false),
                IDENTITY, NOW);

        assertThat(shop.getName()).isEqualTo("Tienda de Ada");
        assertThat(shop.getDescription()).isEqualTo("Cosas bonitas");
        assertThat(shop.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(shop.getCreatedAt()).isEqualTo(NOW);
        assertThat(shop.getUpdatedAt()).isEqualTo(NOW);
        assertThat(shop.getSlug()).isEqualTo("tienda");
        assertThat(shop.getPublicId()).isEqualTo("aB3x");
    }

    @Test
    void exposesNoPublicOperationToChangePublicId() {
        assertThat(Arrays.stream(Shop.class.getMethods())
                .filter(method -> method.getDeclaringClass() == Shop.class)
                .filter(method -> method.getParameterCount() > 0)
                .filter(method -> method.getName().contains("PublicId")))
                .isEmpty();
    }

    @Test
    void openAppliesThemeColors() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", null, THEME, null, false), IDENTITY, NOW);

        assertThat(shop.getTheme().getHeaderBackground()).isEqualTo("#111111");
        assertThat(shop.getTheme().getHeaderBorder()).isEqualTo("#222222");
        assertThat(shop.getTheme().getPrimaryColor()).isEqualTo("#333333");
        assertThat(shop.getTheme().getAccentColor()).isEqualTo("#444444");
        assertThat(shop.getTheme().getComponentBorder()).isEqualTo("#555555");
    }

    @Test
    void newShopWithoutThemeUsesDefaultColors() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", null), IDENTITY, NOW);

        assertThat(shop.getTheme().getHeaderBackground()).isEqualTo(ShopTheme.DEFAULT_HEADER_BACKGROUND);
        assertThat(shop.getTheme().getHeaderBorder()).isEqualTo(ShopTheme.DEFAULT_HEADER_BORDER);
        assertThat(shop.getTheme().getPrimaryColor()).isEqualTo(ShopTheme.DEFAULT_PRIMARY);
        assertThat(shop.getTheme().getAccentColor()).isEqualTo(ShopTheme.DEFAULT_ACCENT);
        assertThat(shop.getTheme().getComponentBorder()).isEqualTo(ShopTheme.DEFAULT_COMPONENT_BORDER);
    }

    @Test
    void exposesDefaultColorValues() {
        assertThat(ShopTheme.DEFAULT_HEADER_BACKGROUND).isEqualTo("#f8f6f3");
        assertThat(ShopTheme.DEFAULT_HEADER_BORDER).isEqualTo("#3f3a35");
        assertThat(ShopTheme.DEFAULT_PRIMARY).isEqualTo("#5b544e");
        assertThat(ShopTheme.DEFAULT_ACCENT).isEqualTo("#bd7228");
        assertThat(ShopTheme.DEFAULT_COMPONENT_BORDER).isEqualTo("#d9d3cd");
        assertThat(ShopTheme.HEX_COLOR_PATTERN).isEqualTo("^#[0-9a-fA-F]{6}$");
    }

    @Test
    void acceptsNameWithOneAndEightyCharacters() {
        Shop single = Shop.open(ACCOUNT_ID, new ShopDetails("a", null), IDENTITY, NOW);
        Shop max = Shop.open(ACCOUNT_ID, new ShopDetails("a".repeat(Shop.NAME_MAX_LENGTH), null), IDENTITY, NOW);

        assertThat(single.getName()).hasSize(1);
        assertThat(max.getName()).hasSize(Shop.NAME_MAX_LENGTH);
    }

    @Test
    void rejectsMissingBlankOrTooLongName() {
        assertThatThrownBy(() -> Shop.open(ACCOUNT_ID, new ShopDetails(null, null), IDENTITY, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Shop.open(ACCOUNT_ID, new ShopDetails("   ", null), IDENTITY, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Shop.open(
                        ACCOUNT_ID, new ShopDetails("a".repeat(Shop.NAME_MAX_LENGTH + 1), null), IDENTITY, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mapsMissingBlankDescriptionToNull() {
        assertThat(Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", null), IDENTITY, NOW).getDescription()).isNull();
        assertThat(Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", "   "), IDENTITY, NOW).getDescription()).isNull();
    }

    @Test
    void acceptsLongDescriptions() {
        String description = "d".repeat(5000);

        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", description), IDENTITY, NOW);

        assertThat(shop.getDescription()).hasSize(description.length());
    }

    @Test
    void updateDetailsReplacesDataThemeAndTimestamp() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", "Vieja"), IDENTITY, NOW);
        ShopThemeDetails newTheme = new ShopThemeDetails(
                "#aaaaaa", "#bbbbbb", "#cccccc", "#dddddd", "#eeeeee");

        shop.updateDetails(
                new ShopDetails("  Nueva tienda  ", "  Nueva descripción  ", newTheme, null, false),
                "nueva-tienda",
                NOW.plusSeconds(60));

        assertThat(shop.getName()).isEqualTo("Nueva tienda");
        assertThat(shop.getDescription()).isEqualTo("Nueva descripción");
        assertThat(shop.getTheme().getHeaderBackground()).isEqualTo("#aaaaaa");
        assertThat(shop.getTheme().getPrimaryColor()).isEqualTo("#cccccc");
        assertThat(shop.getSlug()).isEqualTo("nueva-tienda");
        assertThat(shop.getPublicId()).isEqualTo("aB3x");
        assertThat(shop.getCreatedAt()).isEqualTo(NOW);
        assertThat(shop.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void assignsClearsAndReportsLogo() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", null), IDENTITY, NOW);
        assertThat(shop.hasLogo()).isFalse();

        shop.assignLogo("shops/123/logo");

        assertThat(shop.hasLogo()).isTrue();
        assertThat(shop.getLogoObjectKey()).isEqualTo("shops/123/logo");

        shop.clearLogo();

        assertThat(shop.hasLogo()).isFalse();
        assertThat(shop.getLogoObjectKey()).isNull();
    }
}
