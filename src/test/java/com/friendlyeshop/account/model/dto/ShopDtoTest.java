package com.friendlyeshop.account.model.dto;

import static org.assertj.core.api.Assertions.assertThat;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import com.friendlyeshop.account.model.dto.in.ShopThemeDetails;
import com.friendlyeshop.account.model.dto.out.ShopResponse;
import com.friendlyeshop.account.model.dto.out.ShopThemeResponse;
import com.friendlyeshop.account.model.dto.request.ShopRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ShopDtoTest {
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void responseSerializesExplicitNullsAndDefaultColors() {
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda de Ada", null), NOW);

        String json = jsonMapper.writeValueAsString(ShopResponse.from(shop, null));

        assertThat(json).isEqualTo("{\"name\":\"Tienda de Ada\",\"description\":null,"
                + "\"theme\":{\"headerBackground\":\"#f8f6f3\",\"headerBorder\":\"#3f3a35\","
                + "\"primary\":\"#5b544e\",\"accent\":\"#bd7228\",\"componentBorder\":\"#d9d3cd\"},"
                + "\"logoUrl\":null}");
        assertThat(json).doesNotContain("email");
    }

    @Test
    void responseKeepsStoredColorsAndLogoUrl() {
        ShopThemeDetails theme = new ShopThemeDetails(
                "#aaaaaa", "#bbbbbb", "#cccccc", "#dddddd", "#eeeeee");
        Shop shop = Shop.open(ACCOUNT_ID, new ShopDetails("Tienda", "Descripción", theme, null, false), NOW);
        shop.assignLogo("shops/abc/logo");

        ShopResponse response = ShopResponse.from(shop, "http://api.example.test/accounts/shops/x/image");

        assertThat(response.theme().headerBackground()).isEqualTo("#aaaaaa");
        assertThat(response.theme().primary()).isEqualTo("#cccccc");
        assertThat(response.logoUrl()).isEqualTo("http://api.example.test/accounts/shops/x/image");
        assertThat(response).hasNoNullFieldsOrProperties();
        assertThat(ShopThemeResponse.class.getRecordComponents())
                .extracting(component -> component.getName())
                .containsExactly("headerBackground", "headerBorder", "primary", "accent", "componentBorder");
    }

    @Test
    void requestStripsTextAndThemeColors() {
        ShopRequest request = new ShopRequest(
                "  Tienda  ", "  Descripción  ",
                "  #aaaaaa  ", " #bbbbbb ", " #cccccc ", " #dddddd ", " #eeeeee ",
                null, null);

        assertThat(request.name()).isEqualTo("Tienda");
        assertThat(request.description()).isEqualTo("Descripción");
        assertThat(request.headerBackground()).isEqualTo("#aaaaaa");
        assertThat(request.componentBorder()).isEqualTo("#eeeeee");
    }

    @Test
    void requestAcceptsSixDigitHexadecimalColors() {
        assertThat(validator.validate(validRequest("#a1b2C3")).isEmpty()).isTrue();
    }

    @Test
    void requestRejectsInvalidColors() {
        Set<String> messages = validator.validate(validRequest("azul")).stream()
                .map(violation -> violation.getMessage())
                .collect(Collectors.toSet());

        assertThat(messages).contains("El color de cabecera debe tener el formato #rrggbb.");
    }

    @Test
    void themeDetailsExposeOnlyTheFiveThemeColors() {
        assertThat(ShopThemeDetails.class.getRecordComponents())
                .extracting(component -> component.getName())
                .containsExactly("headerBackground", "headerBorder", "primary", "accent", "componentBorder");
    }

    @Test
    void themeDetailsMapFromRequest() {
        ShopRequest request = validRequest("#010101");

        ShopThemeDetails theme = ShopThemeDetails.from(request);

        assertThat(theme.headerBackground()).isEqualTo("#010101");
        assertThat(theme.headerBorder()).isEqualTo("#222222");
        assertThat(theme.primary()).isEqualTo("#333333");
        assertThat(theme.accent()).isEqualTo("#444444");
        assertThat(theme.componentBorder()).isEqualTo("#555555");
    }

    @Test
    void imageContentDetailsWrapStreamAndType() {
        ShopImageContentDetails content = ShopImageContentDetails.from(
                new ByteArrayInputStream("data".getBytes()), "image/png");

        assertThat(content.contentType()).isEqualTo("image/png");
        assertThat(content.resource()).isNotNull();
    }

    private static ShopRequest validRequest(String headerBackground) {
        return new ShopRequest(
                "Tienda", "Descripción",
                headerBackground, "#222222", "#333333", "#444444", "#555555",
                null, null);
    }
}
