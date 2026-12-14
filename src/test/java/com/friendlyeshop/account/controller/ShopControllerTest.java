package com.friendlyeshop.account.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.config.AuthConfig;
import com.friendlyeshop.account.exception.InvalidShopImageException;
import com.friendlyeshop.account.exception.InvalidShopRequestException;
import com.friendlyeshop.account.exception.NotAuthenticatedException;
import com.friendlyeshop.account.exception.ShopNotFoundException;
import com.friendlyeshop.account.exception.StorageUnavailableException;
import com.friendlyeshop.account.http.cookie.SessionCookieWriter;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import com.friendlyeshop.account.model.dto.out.ShopResponse;
import com.friendlyeshop.account.model.dto.out.ShopThemeResponse;
import com.friendlyeshop.account.service.ShopService;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

@WebMvcTest(controllers = {ShopController.class, PublicShopController.class})@Import(AuthConfig.class)
class ShopControllerTest {
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final UUID SESSION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final ShopResponse SHOP = new ShopResponse(
            "Tienda de Ada",
            "Cosas bonitas",
            new ShopThemeResponse("#111111", "#222222", "#333333", "#444444", "#555555"),
            null);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShopService shopService;

    @Test
    void ownShopReturnsVisualFieldsWhenAuthenticated() throws Exception {
        when(shopService.readOwnShop(SESSION_ID)).thenReturn(SHOP);

        mockMvc.perform(get("/accounts/shop").cookie(sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tienda de Ada"))
                .andExpect(jsonPath("$.theme.headerBackground").value("#111111"))
                .andExpect(jsonPath("$.theme.primary").value("#333333"))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()));
    }

    @Test
    void ownShopRequiresSession() throws Exception {
        when(shopService.readOwnShop(null)).thenThrow(new NotAuthenticatedException());

        mockMvc.perform(get("/accounts/shop"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
    }

    @Test
    void savingShopDelegatesMultipartRequest() throws Exception {
        when(shopService.saveOwnShop(eq(SESSION_ID), any(ShopDetails.class))).thenReturn(SHOP);

        mockMvc.perform(shopForm("  Tienda de Ada  ", "#111111")
                        .param("description", "  Cosas bonitas  ")
                        .file(new MockMultipartFile("logo", "logo.png", "image/png", "data".getBytes()))
                        .cookie(sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tienda de Ada"));

        ArgumentCaptor<ShopDetails> captor = ArgumentCaptor.forClass(ShopDetails.class);
        verify(shopService).saveOwnShop(eq(SESSION_ID), captor.capture());
        ShopDetails details = captor.getValue();
        assertThat(details.name()).isEqualTo("Tienda de Ada");
        assertThat(details.description()).isEqualTo("Cosas bonitas");
        assertThat(details.theme().primary()).isEqualTo("#333333");
        assertThat(details.logo()).isNotNull();
    }

    @Test
    void savingShopRequiresSession() throws Exception {
        when(shopService.saveOwnShop(isNull(), any(ShopDetails.class)))
                .thenThrow(new NotAuthenticatedException());

        mockMvc.perform(shopForm("Tienda", "#111111"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
    }

    @Test
    void publicShopReturnsVisualFieldsWithoutSession() throws Exception {
        when(shopService.readPublicShop(ACCOUNT_ID)).thenReturn(SHOP);

        mockMvc.perform(get("/accounts/shops/{accountId}", ACCOUNT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tienda de Ada"))
                .andExpect(jsonPath("$.theme.componentBorder").value("#555555"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    void publicShopAllowsStorefrontOriginWithCredentials() throws Exception {
        when(shopService.readPublicShop(ACCOUNT_ID)).thenReturn(SHOP);

        mockMvc.perform(get("/accounts/shops/{accountId}", ACCOUNT_ID)
                        .header(HttpHeaders.ORIGIN, "http://store.example.test"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://store.example.test"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void publicShopReportsVendorWithoutShop() throws Exception {
        when(shopService.readPublicShop(ACCOUNT_ID)).thenThrow(ShopNotFoundException.publicShopMissing());

        mockMvc.perform(get("/accounts/shops/{accountId}", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"));
    }

    @Test
    void publicShopReportsUnknownAccount() throws Exception {
        when(shopService.readPublicShop(ACCOUNT_ID)).thenThrow(ShopNotFoundException.accountMissing());

        mockMvc.perform(get("/accounts/shops/{accountId}", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"));
    }

    @Test
    void publicShopImageServesBytesWithContentType() throws Exception {
        byte[] bytes = "logo-bytes".getBytes();
        when(shopService.readShopImage(ACCOUNT_ID)).thenReturn(ShopImageContentDetails.from(
                new ByteArrayInputStream(bytes), "image/png"));

        mockMvc.perform(get("/accounts/shops/{accountId}/image", ACCOUNT_ID))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(content().bytes(bytes));
    }

    @Test
    void publicShopImageReportsMissingLogo() throws Exception {
        when(shopService.readShopImage(ACCOUNT_ID)).thenThrow(ShopNotFoundException.logoMissing());

        mockMvc.perform(get("/accounts/shops/{accountId}/image", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("LOGO_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Ese vendedor todavía no tiene logo."));
    }

    @Test
    void publicShopImageReportsUnknownAccount() throws Exception {
        when(shopService.readShopImage(ACCOUNT_ID)).thenThrow(ShopNotFoundException.accountMissing());

        mockMvc.perform(get("/accounts/shops/{accountId}/image", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"));
    }

    @Test
    void rejectsMissingNameWithoutSaving() throws Exception {
        assertValidationError(shopForm(null, "#111111"), "El nombre de la tienda es obligatorio.");
        verifyNoInteractions(shopService);
    }

    @Test
    void rejectsBlankNameWithoutSaving() throws Exception {
        assertValidationError(shopForm("   ", "#111111"), "El nombre de la tienda es obligatorio.");
        verifyNoInteractions(shopService);
    }

    @Test
    void rejectsTooLongNameWithoutSaving() throws Exception {
        assertValidationError(shopForm("a".repeat(81), "#111111"),
                "El nombre de la tienda no puede superar los 80 caracteres.");
        verifyNoInteractions(shopService);
    }

    @Test
    void rejectsInvalidColorWithoutSaving() throws Exception {
        assertValidationError(shopForm("Tienda", "azul"),
                "El color de cabecera debe tener el formato #rrggbb.");
        verifyNoInteractions(shopService);
    }

    @Test
    void mapsInvalidLogoTypeTo400() throws Exception {
        when(shopService.saveOwnShop(eq(SESSION_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopImageException("El logo debe ser una imagen PNG, JPG o WebP."));

        mockMvc.perform(shopForm("Tienda", "#111111").cookie(sessionCookie()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo debe ser una imagen PNG, JPG o WebP."));
    }

    @Test
    void mapsLogoTooLargeTo400() throws Exception {
        when(shopService.saveOwnShop(eq(SESSION_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopImageException("El logo no puede superar los 2 MB."));

        mockMvc.perform(shopForm("Tienda", "#111111").cookie(sessionCookie()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo no puede superar los 2 MB."));
    }

    @Test
    void mapsLogoConflictTo400() throws Exception {
        when(shopService.saveOwnShop(eq(SESSION_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopRequestException(
                        "No puedes subir un logo y quitarlo en la misma operación."));

        mockMvc.perform(shopForm("Tienda", "#111111").cookie(sessionCookie()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message")
                        .value("No puedes subir un logo y quitarlo en la misma operación."));
    }

    @Test
    void mapsStorageUnavailableTo503() throws Exception {
        when(shopService.saveOwnShop(eq(SESSION_ID), any(ShopDetails.class)))
                .thenThrow(new StorageUnavailableException(
                        "No pudimos guardar o leer el logo. Intentá de nuevo.", new RuntimeException("down")));

        mockMvc.perform(shopForm("Tienda", "#111111").cookie(sessionCookie()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("STORAGE_UNAVAILABLE"));
    }

    private void assertValidationError(MockMultipartHttpServletRequestBuilder request, String expectedMessage)
            throws Exception {
        mockMvc.perform(request.cookie(sessionCookie()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(expectedMessage));
    }

    private static MockMultipartHttpServletRequestBuilder shopForm(String name, String headerBackground) {
        MockMultipartHttpServletRequestBuilder builder = multipart(HttpMethod.PUT, "/accounts/shop")
                .param("headerBackground", headerBackground)
                .param("headerBorder", "#222222")
                .param("primary", "#333333")
                .param("accent", "#444444")
                .param("componentBorder", "#555555");
        if (name != null) {
            builder.param("name", name);
        }
        return builder;
    }

    private static Cookie sessionCookie() {
        return new Cookie(SessionCookieWriter.COOKIE_NAME, SESSION_ID.toString());
    }
}
