package com.friendlyeshop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.client.storage.ImageStorage;
import com.friendlyeshop.account.client.storage.StoredImage;
import com.friendlyeshop.account.http.cookie.SessionCookieWriter;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.SessionRepository;
import com.friendlyeshop.account.repository.ShopRepository;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.web.multipart.MultipartFile;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude="
            + "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration"
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class AccountShopAcceptanceTest {
    private static final byte[] LOGO_BYTES = "logo-bytes".getBytes();

    private static final int MAX_LOGO_BYTES = 2_097_152;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private ShopRepository shopRepository;

    @MockitoBean
    private ImageStorage imageStorage;

    @BeforeEach
    void cleanDatabase() {
        shopRepository.deleteAll();
        sessionRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    void sellerCustomizesShopAndAnonymousVisitorReadsTheSameVisualFields() throws Exception {
        Account seller = seedAccount("seller-sub", "seller@example.com", "Seller");
        Cookie cookie = seedSession(seller);
        stubStorage();

        mockMvc.perform(shopForm(cookie, "Tienda de Ada")
                        .param("description", "Cosas bonitas")
                        .file(logoFile("image/png", 8)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tienda de Ada"))
                .andExpect(jsonPath("$.description").value("Cosas bonitas"))
                .andExpect(jsonPath("$.theme.headerBackground").value("#111111"))
                .andExpect(jsonPath("$.theme.primary").value("#333333"))
                .andExpect(jsonPath("$.logoUrl").value(
                        "http://api.example.test/accounts/shops/" + seller.getId() + "/image"));

        assertThat(shopRepository.count()).isEqualTo(1);
        Shop saved = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(saved.hasLogo()).isTrue();

        mockMvc.perform(shopForm(cookie, "Tienda nueva"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tienda nueva"))
                .andExpect(jsonPath("$.logoUrl").value(
                        "http://api.example.test/accounts/shops/" + seller.getId() + "/image"));

        assertThat(shopRepository.count()).isEqualTo(1);
        Shop updated = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(updated.getName()).isEqualTo("Tienda nueva");
        assertThat(updated.getLogoObjectKey()).isEqualTo(saved.getLogoObjectKey());

        MvcResult publicResult = mockMvc.perform(get("/accounts/shops/{accountId}", seller.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tienda nueva"))
                .andExpect(jsonPath("$.theme.headerBorder").value("#222222"))
                .andExpect(jsonPath("$.theme.componentBorder").value("#555555"))
                .andExpect(jsonPath("$.logoUrl").value(
                        "http://api.example.test/accounts/shops/" + seller.getId() + "/image"))
                .andReturn();
        assertThat(publicResult.getResponse().getContentAsString()).doesNotContain("email");

        mockMvc.perform(get("/accounts/shops/{accountId}/image", seller.getId()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(content().bytes(LOGO_BYTES));

        Account stranger = seedAccount("stranger-sub", "stranger@example.com", "Stranger");
        mockMvc.perform(get("/accounts/shops/{accountId}", stranger.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Ese vendedor todavía no tiene tienda."));

        mockMvc.perform(get("/accounts/shops/{accountId}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"));

        mockMvc.perform(shopFormWithoutCookie("Intruso"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));

        assertThat(shopRepository.count()).isEqualTo(1);
    }

    @Test
    void removeLogoClearsTheLogoAndImageBecomesNotFound() throws Exception {
        Account seller = seedAccount("remove-sub", "remove@example.com", "Seller");
        Cookie cookie = seedSession(seller);
        stubStorage();

        mockMvc.perform(shopForm(cookie, "Tienda").file(logoFile("image/png", 8)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.logoUrl").isNotEmpty());

        mockMvc.perform(shopForm(cookie, "Tienda").param("removeLogo", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.logoUrl").value(nullValue()));

        assertThat(shopRepository.findByAccountId(seller.getId()).orElseThrow().hasLogo()).isFalse();

        mockMvc.perform(get("/accounts/shops/{accountId}/image", seller.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("LOGO_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Ese vendedor todavía no tiene logo."));
    }

    @Test
    void rejectsOversizedLogoWithoutChangingTheShop() throws Exception {
        Account seller = seedAccount("oversize-sub", "oversize@example.com", "Seller");
        Cookie cookie = seedSession(seller);

        mockMvc.perform(shopForm(cookie, "Tienda base"))
                .andExpect(status().isOk());

        mockMvc.perform(shopForm(cookie, "Tienda cambiada")
                        .file(logoFile("image/png", MAX_LOGO_BYTES + 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo no puede superar los 2 MB."));

        Shop shop = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(shop.getName()).isEqualTo("Tienda base");
        assertThat(shop.hasLogo()).isFalse();
    }

    @Test
    void rejectsLogoFileTogetherWithRemoveFlagWithoutChangingTheShop() throws Exception {
        Account seller = seedAccount("conflict-sub", "conflict@example.com", "Seller");
        Cookie cookie = seedSession(seller);
        stubStorage();

        mockMvc.perform(shopForm(cookie, "Tienda").file(logoFile("image/png", 8)))
                .andExpect(status().isOk());
        Shop withLogo = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        String originalLogoKey = withLogo.getLogoObjectKey();

        mockMvc.perform(shopForm(cookie, "Tienda")
                        .param("removeLogo", "true")
                        .file(logoFile("image/png", 8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message")
                        .value("No puedes subir un logo y quitarlo en la misma operación."));

        Shop shop = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(shop.getName()).isEqualTo("Tienda");
        assertThat(shop.getLogoObjectKey()).isEqualTo(originalLogoKey);
    }

    @Test
    void shopWithoutCustomizationReturnsDefaultColorsAndNoLogo() throws Exception {
        Account seller = seedAccount("default-sub", "default@example.com", "Seller");
        shopRepository.save(Shop.open(seller.getId(), new ShopDetails("Básica", null), Instant.now()));

        mockMvc.perform(get("/accounts/shops/{accountId}", seller.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.theme.headerBackground").value("#f8f6f3"))
                .andExpect(jsonPath("$.theme.headerBorder").value("#3f3a35"))
                .andExpect(jsonPath("$.theme.primary").value("#5b544e"))
                .andExpect(jsonPath("$.theme.accent").value("#bd7228"))
                .andExpect(jsonPath("$.theme.componentBorder").value("#d9d3cd"))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()));
    }

    @Test
    void anotherAccountCannotModifyTheSellersShop() throws Exception {
        Account seller = seedAccount("owner-sub", "owner@example.com", "Owner");
        seedSession(seller);
        shopRepository.save(Shop.open(
                seller.getId(), new ShopDetails("Tienda del dueño", "Original"), Instant.now()));

        Account other = seedAccount("other-sub", "other@example.com", "Other");
        Cookie otherCookie = seedSession(other);

        mockMvc.perform(shopForm(otherCookie, "Tienda ajena"))
                .andExpect(status().isOk());

        Shop sellerShop = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(sellerShop.getName()).isEqualTo("Tienda del dueño");
        assertThat(sellerShop.getDescription()).isEqualTo("Original");
        assertThat(shopRepository.count()).isEqualTo(2);
    }

    private void stubStorage() {
        when(imageStorage.store(any(UUID.class), any())).thenAnswer(invocation -> new StoredImage(
                "shops/" + invocation.getArgument(0) + "/logo",
                invocation.getArgument(1, MultipartFile.class).getContentType()));
        when(imageStorage.load(anyString())).thenReturn(ShopImageContentDetails.from(
                new ByteArrayInputStream(LOGO_BYTES), "image/png"));
    }

    private Account seedAccount(String googleSub, String email, String displayName) {
        return accountRepository.save(Account.open(googleSub, email, displayName, Instant.now()));
    }

    private Cookie seedSession(Account account) {
        UUID sessionId = sessionRepository.save(Session.open(account.getId(), Instant.now())).getId();
        return new Cookie(SessionCookieWriter.COOKIE_NAME, sessionId.toString());
    }

    private static MockMultipartFile logoFile(String contentType, int size) {
        return new MockMultipartFile("logo", "logo.png", contentType, new byte[size]);
    }

    private static MockMultipartHttpServletRequestBuilder shopForm(Cookie cookie, String name) {
        return shopFormWithoutCookie(name).cookie(cookie);
    }

    private static MockMultipartHttpServletRequestBuilder shopFormWithoutCookie(String name) {
        return multipart(HttpMethod.PUT, "/accounts/shop")
                .param("name", name)
                .param("headerBackground", "#111111")
                .param("headerBorder", "#222222")
                .param("primary", "#333333")
                .param("accent", "#444444")
                .param("componentBorder", "#555555");
    }
}
