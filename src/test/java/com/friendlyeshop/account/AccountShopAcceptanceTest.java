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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import com.friendlyeshop.account.client.storage.ImageStorage;
import com.friendlyeshop.account.client.storage.StoredImage;
import com.friendlyeshop.account.constants.AuthCookies;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopIdentityDetails;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.ShopRepository;
import com.friendlyeshop.account.repository.ShopSpecRepository;
import com.friendlyeshop.account.testsupport.CsrfTestSupport;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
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

    private static final int MAX_LOGO_BYTES = 10_485_760;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private ShopSpecRepository shopSpecRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private ImageStorage imageStorage;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    private CsrfTestSupport csrf;

    @BeforeEach
    void cleanDatabase() throws Exception {
        shopSpecRepository.deleteAll();
        shopRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM spring_session");
        accountRepository.deleteAll();
        csrf = CsrfTestSupport.fetch(mockMvc);
    }

    @Test
    void sellerCreatesAndUpdatesShopAndAnonymousVisitorsUsePublicLinks() throws Exception {
        Account seller = seedAccount("seller@example.com", "Seller");
        Cookie cookie = seedSession(seller);
        stubStorage();

        MvcResult createResult = mockMvc.perform(shopForm(cookie, "Tienda de Ada")
                        .param("description", "Cosas bonitas")
                        .param("publicId", "!!!!")
                        .file(logoFile("image/png", 8)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sellerAccountId").value(seller.getId().toString()))
                .andExpect(jsonPath("$.slug").value("tienda-de-ada"))
                .andExpect(jsonPath("$.name").value("Tienda de Ada"))
                .andExpect(jsonPath("$.description").value("Cosas bonitas"))
                .andExpect(jsonPath("$.theme.headerBackground").value("#111111"))
                .andExpect(jsonPath("$.theme.primary").value("#333333"))
                .andExpect(jsonPath("$.logoUrl").value(
                        "http://api.example.test/accounts/shops/" + seller.getId() + "/image"))
                .andReturn();

        assertThat(shopRepository.count()).isEqualTo(1);
        Shop saved = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(saved.hasLogo()).isTrue();
        assertThat(saved.getPublicId()).matches("^[A-Za-z0-9]{4}$").isNotEqualTo("!!!!");
        assertThat(createResult.getResponse().getContentAsString())
                .contains("\"publicId\":\"" + saved.getPublicId() + "\"");
        String publicId = saved.getPublicId();
        String oldLink = saved.getSlug() + "-" + publicId;

        mockMvc.perform(shopForm(cookie, "Tienda nueva").param("slug", "mi-marca"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("mi-marca"))
                .andExpect(jsonPath("$.publicId").value(publicId))
                .andExpect(jsonPath("$.name").value("Tienda nueva"))
                .andExpect(jsonPath("$.logoUrl").value(
                        "http://api.example.test/accounts/shops/" + seller.getId() + "/image"));

        assertThat(shopRepository.count()).isEqualTo(1);
        Shop updated = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(updated.getName()).isEqualTo("Tienda nueva");
        assertThat(updated.getSlug()).isEqualTo("mi-marca");
        assertThat(updated.getPublicId()).isEqualTo(publicId);
        assertThat(updated.getLogoObjectKey()).isEqualTo(saved.getLogoObjectKey());

        MvcResult publicResult = mockMvc.perform(get("/accounts/shops/{shopSlug}", oldLink))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sellerAccountId").value(seller.getId().toString()))
                .andExpect(jsonPath("$.slug").value("mi-marca"))
                .andExpect(jsonPath("$.publicId").value(publicId))
                .andExpect(jsonPath("$.name").value("Tienda nueva"))
                .andExpect(jsonPath("$.theme.background").value("#222222"))
                .andExpect(jsonPath("$.theme.card").value("#555555"))
                .andExpect(jsonPath("$.logoUrl").value(
                        "http://api.example.test/accounts/shops/" + seller.getId() + "/image"))
                .andReturn();
        String publicBody = publicResult.getResponse().getContentAsString();
        assertThat(publicBody).doesNotContain("email").doesNotContain("password").doesNotContain("credentials");

        mockMvc.perform(get("/accounts/shops/{shopSlug}", publicId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sellerAccountId").value(seller.getId().toString()))
                .andExpect(jsonPath("$.slug").value("mi-marca"))
                .andExpect(jsonPath("$.publicId").value(publicId));

        mockMvc.perform(get("/accounts/shops/by-account/{sellerAccountId}", seller.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sellerAccountId").value(seller.getId().toString()))
                .andExpect(jsonPath("$.slug").value("mi-marca"))
                .andExpect(jsonPath("$.publicId").value(publicId))
                .andExpect(jsonPath("$.name").value("Tienda nueva"))
                .andExpect(jsonPath("$.email").doesNotExist());

        mockMvc.perform(get("/accounts/shops/{sellerAccountId}/image", seller.getId()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(content().bytes(LOGO_BYTES));

        Account stranger = seedAccount("stranger@example.com", "Stranger");
        mockMvc.perform(get("/accounts/shops/by-account/{sellerAccountId}", stranger.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Ese vendedor todavía no tiene tienda."));

        mockMvc.perform(get("/accounts/shops/by-account/{sellerAccountId}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La cuenta indicada no existe."));

        mockMvc.perform(get("/accounts/shops/{shopSlug}", seller.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La tienda indicada no existe."));

        mockMvc.perform(get("/accounts/shops/{shopSlug}", "abc"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"));

        mockMvc.perform(shopFormWithoutCookie("Intruso"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));

        mockMvc.perform(shopForm(cookie, "Tienda nueva").param("slug", "admin"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Ese slug está reservado. Elegí otro."));

        mockMvc.perform(shopForm(cookie, "Tienda nueva").param("publicId", "!!!!"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(
                        "El identificador público de la tienda no se puede cambiar."));

        Shop unchanged = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(unchanged.getSlug()).isEqualTo("mi-marca");
        assertThat(shopRepository.count()).isEqualTo(1);
    }

    @Test
    void actuatorHealthRemainsAvailableWithoutSession() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void removeLogoClearsTheLogoAndImageBecomesNotFound() throws Exception {
        Account seller = seedAccount("remove@example.com", "Seller");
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
        Account seller = seedAccount("oversize@example.com", "Seller");
        Cookie cookie = seedSession(seller);

        mockMvc.perform(shopForm(cookie, "Tienda base"))
                .andExpect(status().isOk());

        mockMvc.perform(shopForm(cookie, "Tienda cambiada")
                        .file(logoFile("image/png", MAX_LOGO_BYTES + 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("El logo no puede superar los 10 MB."));

        Shop shop = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(shop.getName()).isEqualTo("Tienda base");
        assertThat(shop.hasLogo()).isFalse();
    }

    @Test
    void rejectsLogoFileTogetherWithRemoveFlagWithoutChangingTheShop() throws Exception {
        Account seller = seedAccount("conflict@example.com", "Seller");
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
        Account seller = seedAccount("default@example.com", "Seller");
        shopRepository.save(openShop(seller.getId(), new ShopDetails("Básica", null)));

        mockMvc.perform(get("/accounts/shops/by-account/{sellerAccountId}", seller.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.theme.headerBackground").value("#f8f6f3"))
                .andExpect(jsonPath("$.theme.background").value("#e9dbcd"))
                .andExpect(jsonPath("$.theme.primary").value("#5b544e"))
                .andExpect(jsonPath("$.theme.highlight").value("#bd7228"))
                .andExpect(jsonPath("$.theme.card").value("#f5f5f5"))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()));
    }

    @Test
    void anotherAccountCannotModifyTheSellersShop() throws Exception {
        Account seller = seedAccount("owner@example.com", "Owner");
        seedSession(seller);
        shopRepository.save(openShop(
                seller.getId(), new ShopDetails("Tienda del dueño", "Original")));

        Account other = seedAccount("other@example.com", "Other");
        Cookie otherCookie = seedSession(other);

        mockMvc.perform(shopForm(otherCookie, "Tienda ajena"))
                .andExpect(status().isOk());

        Shop sellerShop = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(sellerShop.getName()).isEqualTo("Tienda del dueño");
        assertThat(sellerShop.getDescription()).isEqualTo("Original");
        assertThat(shopRepository.count()).isEqualTo(2);
    }

    private static Shop openShop(UUID accountId, ShopDetails details) {
        String publicId = UUID.randomUUID().toString().replace("-", "").substring(0, 4).toUpperCase();
        return Shop.open(accountId, details, ShopIdentityDetails.from("tienda", publicId), Instant.now());
    }

    private void stubStorage() {
        when(imageStorage.store(any(UUID.class), any())).thenAnswer(invocation -> new StoredImage(
                "shops/" + invocation.getArgument(0) + "/logo",
                invocation.getArgument(1, MultipartFile.class).getContentType()));
        when(imageStorage.load(anyString())).thenReturn(ShopImageContentDetails.from(
                new ByteArrayInputStream(LOGO_BYTES), "image/png"));
    }

    private Account seedAccount(String email, String displayName) {
        Instant now = Instant.now();
        Account account = Account.openManual(
                email, passwordEncoder.encode("password123"), displayName, "Seller", now);
        account.verifyEmail(now);
        return accountRepository.save(account);
    }

    private Cookie seedSession(Account account) throws Exception {
        MvcResult login = mockMvc.perform(post("/accounts/login")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + account.getEmail()
                                + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        List<String> cookies = login.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        return cookies.stream()
                .filter(value -> value.startsWith(AuthCookies.SESSION + "="))
                .findFirst()
                .map(value -> new Cookie(AuthCookies.SESSION, cookieValue(value)))
                .orElseThrow();
    }

    private static String cookieValue(String setCookie) {
        String prefix = AuthCookies.SESSION + "=";
        int start = setCookie.indexOf(prefix) + prefix.length();
        int end = setCookie.indexOf(';', start);
        return setCookie.substring(start, end);
    }

    private static MockMultipartFile logoFile(String contentType, int size) {
        return new MockMultipartFile("logo", "logo.png", contentType, new byte[size]);
    }

    private MockMultipartHttpServletRequestBuilder shopForm(Cookie cookie, String name) {
        return shopFormWithoutCookie(name).cookie(cookie);
    }

    private MockMultipartHttpServletRequestBuilder shopFormWithoutCookie(String name) {
        return multipart(HttpMethod.PUT, "/accounts/shop")
                .with(csrf.postProcessor())
                .param("name", name)
                .param("headerBackground", "#111111")
                .param("background", "#222222")
                .param("primary", "#333333")
                .param("highlight", "#444444")
                .param("card", "#555555");
    }
}
