package com.friendlyeshop.account.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.exception.InvalidShopImageException;
import com.friendlyeshop.account.exception.InvalidShopRequestException;
import com.friendlyeshop.account.exception.ShopNotFoundException;
import com.friendlyeshop.account.exception.StorageUnavailableException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import com.friendlyeshop.account.model.dto.out.ShopResponse;
import com.friendlyeshop.account.model.dto.out.ShopThemeResponse;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.security.AccountUserDetailsService;
import com.friendlyeshop.account.service.GoogleLoginService;
import com.friendlyeshop.account.service.ShopService;
import com.friendlyeshop.account.testsupport.SecurityWebTestConfig;
import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

@WebMvcTest(controllers = {ShopController.class, PublicShopController.class})
@Import(SecurityWebTestConfig.class)
class ShopControllerTest {
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final String SHOP_SLUG = "slug-actual-aB3x";

    private static final ShopResponse SHOP = new ShopResponse(
            ACCOUNT_ID,
            "tienda-de-ada",
            "aB3x",
            "Tienda de Ada",
            "Cosas bonitas",
            new ShopThemeResponse("#111111", "#222222", "#333333", "#444444", "#555555"),
            null);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShopService shopService;

    @MockitoBean
    private AccountUserDetailsService accountUserDetailsService;

    @MockitoBean
    private GoogleLoginService googleLoginService;

    @Test
    void ownShopReturnsVisualFieldsWhenAuthenticated() throws Exception {
        when(shopService.readOwnShop(ACCOUNT_ID)).thenReturn(SHOP);

        mockMvc.perform(get("/accounts/shop").with(authentication(accountAuthentication())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sellerAccountId").value(ACCOUNT_ID.toString()))
                .andExpect(jsonPath("$.slug").value("tienda-de-ada"))
                .andExpect(jsonPath("$.publicId").value("aB3x"))
                .andExpect(jsonPath("$.name").value("Tienda de Ada"))
                .andExpect(jsonPath("$.theme.headerBackground").value("#111111"))
                .andExpect(jsonPath("$.theme.primary").value("#333333"))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()));
    }

    @Test
    void ownShopRequiresSession() throws Exception {
        mockMvc.perform(get("/accounts/shop"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"))
                .andExpect(jsonPath("$.message")
                        .value("Necesitás iniciar sesión para administrar tu tienda."));
        verifyNoInteractions(shopService);
    }

    @Test
    void savingShopDelegatesMultipartRequest() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class))).thenReturn(SHOP);

        mockMvc.perform(shopForm("  Tienda de Ada  ", "#111111")
                        .param("description", "  Cosas bonitas  ")
                        .param("slug", "  mi-marca  ")
                        .param("publicId", "aB3x")
                        .file(new MockMultipartFile("logo", "logo.png", "image/png", "data".getBytes()))
                        .with(authentication(accountAuthentication())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("tienda-de-ada"))
                .andExpect(jsonPath("$.publicId").value("aB3x"))
                .andExpect(jsonPath("$.name").value("Tienda de Ada"));

        ArgumentCaptor<ShopDetails> captor = ArgumentCaptor.forClass(ShopDetails.class);
        verify(shopService).saveOwnShop(eq(ACCOUNT_ID), captor.capture());
        ShopDetails details = captor.getValue();
        assertThat(details.name()).isEqualTo("Tienda de Ada");
        assertThat(details.description()).isEqualTo("Cosas bonitas");
        assertThat(details.slug()).isEqualTo("mi-marca");
        assertThat(details.publicId()).isEqualTo("aB3x");
        assertThat(details.theme().primary()).isEqualTo("#333333");
        assertThat(details.logo()).isNotNull();
    }

    @Test
    void savingShopAcceptsOmittedSlugAndPublicId() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class))).thenReturn(SHOP);

        mockMvc.perform(shopForm("Tienda", "#111111"))
                .andExpect(status().isOk());

        ArgumentCaptor<ShopDetails> captor = ArgumentCaptor.forClass(ShopDetails.class);
        verify(shopService).saveOwnShop(eq(ACCOUNT_ID), captor.capture());
        assertThat(captor.getValue().slug()).isNull();
        assertThat(captor.getValue().publicId()).isNull();
    }

    @Test
    void savingShopRequiresSession() throws Exception {
        mockMvc.perform(shopFormWithoutAuthentication("Tienda", "#111111"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
    }

    @Test
    void publicShopReturnsVisualFieldsWithoutSession() throws Exception {
        when(shopService.readPublicShopBySlug(SHOP_SLUG)).thenReturn(SHOP);

        mockMvc.perform(get("/accounts/shops/{shopSlug}", SHOP_SLUG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sellerAccountId").value(ACCOUNT_ID.toString()))
                .andExpect(jsonPath("$.slug").value("tienda-de-ada"))
                .andExpect(jsonPath("$.publicId").value("aB3x"))
                .andExpect(jsonPath("$.name").value("Tienda de Ada"))
                .andExpect(jsonPath("$.theme.card").value("#555555"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    void publicShopAllowsStorefrontOriginWithCredentials() throws Exception {
        when(shopService.readPublicShopBySlug(SHOP_SLUG)).thenReturn(SHOP);

        mockMvc.perform(get("/accounts/shops/{shopSlug}", SHOP_SLUG)
                        .header(HttpHeaders.ORIGIN, "http://store.example.test"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://store.example.test"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void publicShopReportsMissingShopLink() throws Exception {
        when(shopService.readPublicShopBySlug(SHOP_SLUG)).thenThrow(ShopNotFoundException.shopLinkMissing());

        mockMvc.perform(get("/accounts/shops/{shopSlug}", SHOP_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La tienda indicada no existe."));
    }

    @Test
    void publicShopReportsUuidAsNotFound() throws Exception {
        when(shopService.readPublicShopBySlug(ACCOUNT_ID.toString()))
                .thenThrow(ShopNotFoundException.shopLinkMissing());

        mockMvc.perform(get("/accounts/shops/{shopSlug}", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"));
    }

    @Test
    void publicShopByAccountReturnsPublicFieldsWithoutSession() throws Exception {
        when(shopService.readPublicShop(ACCOUNT_ID)).thenReturn(SHOP);

        mockMvc.perform(get("/accounts/shops/by-account/{sellerAccountId}", ACCOUNT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sellerAccountId").value(ACCOUNT_ID.toString()))
                .andExpect(jsonPath("$.slug").value("tienda-de-ada"))
                .andExpect(jsonPath("$.publicId").value("aB3x"))
                .andExpect(jsonPath("$.name").value("Tienda de Ada"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    void publicShopByAccountReportsVendorWithoutShop() throws Exception {
        when(shopService.readPublicShop(ACCOUNT_ID)).thenThrow(ShopNotFoundException.publicShopMissing());

        mockMvc.perform(get("/accounts/shops/by-account/{sellerAccountId}", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Ese vendedor todavía no tiene tienda."));
    }

    @Test
    void publicShopByAccountReportsUnknownAccount() throws Exception {
        when(shopService.readPublicShop(ACCOUNT_ID)).thenThrow(ShopNotFoundException.accountMissing());

        mockMvc.perform(get("/accounts/shops/by-account/{sellerAccountId}", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La cuenta indicada no existe."));
    }

    @Test
    void publicShopImageServesBytesWithContentType() throws Exception {
        byte[] bytes = "logo-bytes".getBytes();
        when(shopService.readShopImage(ACCOUNT_ID)).thenReturn(ShopImageContentDetails.from(
                new ByteArrayInputStream(bytes), "image/png"));

        mockMvc.perform(get("/accounts/shops/{sellerAccountId}/image", ACCOUNT_ID))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(content().bytes(bytes));
    }

    @Test
    void publicShopImageReportsMissingLogo() throws Exception {
        when(shopService.readShopImage(ACCOUNT_ID)).thenThrow(ShopNotFoundException.logoMissing());

        mockMvc.perform(get("/accounts/shops/{sellerAccountId}/image", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("LOGO_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Ese vendedor todavía no tiene logo."));
    }

    @Test
    void publicShopImageReportsUnknownAccount() throws Exception {
        when(shopService.readShopImage(ACCOUNT_ID)).thenThrow(ShopNotFoundException.accountMissing());

        mockMvc.perform(get("/accounts/shops/{sellerAccountId}/image", ACCOUNT_ID))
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
    void mapsInvalidSlugTo400() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopRequestException(
                        "El slug solo puede tener minúsculas, números y guiones simples de hasta 80 caracteres."));

        mockMvc.perform(shopForm("Tienda", "#111111").param("slug", "Mi Tienda"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(
                        "El slug solo puede tener minúsculas, números y guiones simples de hasta 80 caracteres."));
    }

    @Test
    void mapsReservedSlugTo400() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopRequestException("Ese slug está reservado. Elegí otro."));

        mockMvc.perform(shopForm("Tienda", "#111111").param("slug", "admin"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Ese slug está reservado. Elegí otro."));
    }

    @Test
    void mapsImmutablePublicIdTo400() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopRequestException(
                        "El identificador público de la tienda no se puede cambiar."));

        mockMvc.perform(shopForm("Tienda", "#111111").param("publicId", "ZZZZ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(
                        "El identificador público de la tienda no se puede cambiar."));
    }

    @Test
    void mapsInvalidLogoTypeTo400() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopImageException("El logo debe ser una imagen PNG, JPG o WebP."));

        mockMvc.perform(shopForm("Tienda", "#111111"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo debe ser una imagen PNG, JPG o WebP."));
    }

    @Test
    void mapsLogoTooLargeTo400() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopImageException("El logo no puede superar los 10 MB."));

        mockMvc.perform(shopForm("Tienda", "#111111"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo no puede superar los 10 MB."));
    }

    @Test
    void mapsLogoConflictTo400() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class)))
                .thenThrow(new InvalidShopRequestException(
                        "No puedes subir un logo y quitarlo en la misma operación."));

        mockMvc.perform(shopForm("Tienda", "#111111"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message")
                        .value("No puedes subir un logo y quitarlo en la misma operación."));
    }

    @Test
    void mapsStorageUnavailableTo503() throws Exception {
        when(shopService.saveOwnShop(eq(ACCOUNT_ID), any(ShopDetails.class)))
                .thenThrow(new StorageUnavailableException(
                        "No pudimos guardar o leer el logo. Intentá de nuevo.", new RuntimeException("down")));

        mockMvc.perform(shopForm("Tienda", "#111111"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("STORAGE_UNAVAILABLE"));
    }

    private void assertValidationError(MockMultipartHttpServletRequestBuilder request, String expectedMessage)
            throws Exception {
        mockMvc.perform(request.with(authentication(accountAuthentication())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(expectedMessage));
    }

    private static MockMultipartHttpServletRequestBuilder shopForm(String name, String headerBackground) {
        return shopFormFields(name, headerBackground)
                .with(csrf())
                .with(authentication(accountAuthentication()));
    }

    private static MockMultipartHttpServletRequestBuilder shopFormWithoutAuthentication(
            String name, String headerBackground) {
        return shopFormFields(name, headerBackground).with(csrf());
    }

    private static MockMultipartHttpServletRequestBuilder shopFormFields(
            String name, String headerBackground) {
        MockMultipartHttpServletRequestBuilder builder = multipart(HttpMethod.PUT, "/accounts/shop")
                .param("headerBackground", headerBackground)
                .param("background", "#222222")
                .param("primary", "#333333")
                .param("highlight", "#444444")
                .param("card", "#555555");
        if (name != null) {
            builder.param("name", name);
        }
        return builder;
    }

    private static Authentication accountAuthentication() {
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(ACCOUNT_ID);
        when(account.getEmail()).thenReturn("ada@example.com");
        when(account.composeName()).thenReturn("Ada");
        when(account.getPasswordHash()).thenReturn("hash");
        when(account.isEmailVerified()).thenReturn(true);
        when(account.getRole()).thenReturn("USER");
        AccountUserDetails principal = AccountUserDetails.from(account);
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
