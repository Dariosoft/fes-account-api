package com.friendlyeshop.account.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.model.dto.request.ShopRequest;
import jakarta.validation.Valid;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

class ShopExceptionHandlerTest {
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void mapsNotAuthenticatedTo401() throws Exception {
        mockMvc.perform(get("/probe/not-authenticated"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"))
                .andExpect(jsonPath("$.message").value("Necesitás iniciar sesión para administrar tu tienda."));
    }

    @Test
    void mapsMissingOwnShopTo404() throws Exception {
        mockMvc.perform(get("/probe/own-shop-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Todavía no configuraste tu tienda."));
    }

    @Test
    void mapsMissingPublicShopTo404() throws Exception {
        mockMvc.perform(get("/probe/public-shop-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Ese vendedor todavía no tiene tienda."));
    }

    @Test
    void mapsMissingAccountTo404() throws Exception {
        mockMvc.perform(get("/probe/account-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La cuenta indicada no existe."));
    }

    @Test
    void mapsMissingLogoTo404() throws Exception {
        mockMvc.perform(get("/probe/logo-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("LOGO_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Ese vendedor todavía no tiene logo."));
    }

    @Test
    void mapsMissingShopLinkTo404() throws Exception {
        mockMvc.perform(get("/probe/shop-link-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La tienda indicada no existe."));
    }

    @Test
    void mapsMissingShopSpecsTo404() throws Exception {
        mockMvc.perform(get("/probe/shop-specs-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La tienda indicada no tiene configuración."));
    }

    @Test
    void mapsAddressNotFoundTo404() throws Exception {
        mockMvc.perform(get("/probe/address-not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ADDRESS_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La dirección no existe."));
    }

    @Test
    void mapsInvalidAddressRequestTo400() throws Exception {
        mockMvc.perform(get("/probe/invalid-address"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("La calle es obligatoria."));
    }

    @Test
    void mapsInvalidShopSpecRequestTo400() throws Exception {
        mockMvc.perform(get("/probe/invalid-shop-spec"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El método de contacto debe ser email o whatsapp."));
    }

    @Test
    void mapsInvalidBodyTo400WithSpanishMessage() throws Exception {
        mockMvc.perform(post("/probe/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \",\"headerBackground\":\"#111111\","
                                + "\"background\":\"#222222\",\"primary\":\"#333333\","
                                + "\"highlight\":\"#444444\",\"card\":\"#555555\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El nombre de la tienda es obligatorio."));
    }

    @Test
    void mapsInvalidLogoTypeTo400() throws Exception {
        mockMvc.perform(get("/probe/invalid-image"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo debe ser una imagen PNG, JPG o WebP."));
    }

    @Test
    void mapsLogoTooLargeTo400() throws Exception {
        mockMvc.perform(get("/probe/invalid-size"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo no puede superar los 10 MB."));
    }

    @Test
    void mapsLogoConflictTo400() throws Exception {
        mockMvc.perform(get("/probe/invalid-request"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message")
                        .value("No puedes subir un logo y quitarlo en la misma operación."));
    }

    @Test
    void mapsMaxUploadSizeTo400() throws Exception {
        mockMvc.perform(get("/probe/max-upload"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo no puede superar los 10 MB."));
    }

    @Test
    void mapsStorageUnavailableTo503() throws Exception {
        mockMvc.perform(get("/probe/storage-unavailable"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("STORAGE_UNAVAILABLE"))
                .andExpect(jsonPath("$.message")
                        .value("No pudimos guardar o leer el logo. Intentá de nuevo."));
    }

    @RestController
    public static class ProbeController {
        @GetMapping("/probe/not-authenticated")
        public void notAuthenticated() {
            throw new NotAuthenticatedException();
        }

        @GetMapping("/probe/own-shop-missing")
        public void ownShopMissing() {
            throw ShopNotFoundException.ownShopMissing();
        }

        @GetMapping("/probe/public-shop-missing")
        public void publicShopMissing() {
            throw ShopNotFoundException.publicShopMissing();
        }

        @GetMapping("/probe/account-missing")
        public void accountMissing() {
            throw ShopNotFoundException.accountMissing();
        }

        @GetMapping("/probe/logo-missing")
        public void logoMissing() {
            throw ShopNotFoundException.logoMissing();
        }

        @GetMapping("/probe/shop-link-missing")
        public void shopLinkMissing() {
            throw ShopNotFoundException.shopLinkMissing();
        }

        @GetMapping("/probe/shop-specs-missing")
        public void shopSpecsMissing() {
            throw ShopNotFoundException.shopSpecsMissing();
        }

        @GetMapping("/probe/address-not-found")
        public void addressNotFound() {
            throw new AddressNotFoundException();
        }

        @GetMapping("/probe/invalid-address")
        public void invalidAddress() {
            throw new InvalidAddressRequestException("La calle es obligatoria.");
        }

        @GetMapping("/probe/invalid-shop-spec")
        public void invalidShopSpec() {
            throw new InvalidShopSpecRequestException("El método de contacto debe ser email o whatsapp.");
        }

        @GetMapping("/probe/invalid-image")
        public void invalidImage() {
            throw new InvalidShopImageException("El logo debe ser una imagen PNG, JPG o WebP.");
        }

        @GetMapping("/probe/invalid-size")
        public void invalidSize() {
            throw new InvalidShopImageException("El logo no puede superar los 10 MB.");
        }

        @GetMapping("/probe/invalid-request")
        public void invalidRequest() {
            throw new InvalidShopRequestException(
                    "No puedes subir un logo y quitarlo en la misma operación.");
        }

        @GetMapping("/probe/max-upload")
        public void maxUpload() {
            throw new MaxUploadSizeExceededException(2097152L);
        }

        @GetMapping("/probe/storage-unavailable")
        public void storageUnavailable() {
            throw new StorageUnavailableException(
                    "No pudimos guardar o leer el logo. Intentá de nuevo.", new RuntimeException("down"));
        }

        @PostMapping("/probe/validate")
        public void validate(@Valid @RequestBody ShopRequest request) {
        }
    }
}
