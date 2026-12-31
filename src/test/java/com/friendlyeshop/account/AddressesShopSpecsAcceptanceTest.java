package com.friendlyeshop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.constants.AuthCookies;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Address;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.ShopSpec;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopIdentityDetails;
import com.friendlyeshop.account.model.enums.ContactMethod;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.AddressRepository;
import com.friendlyeshop.account.repository.ShopRepository;
import com.friendlyeshop.account.repository.ShopSpecRepository;
import com.friendlyeshop.account.service.ShopSpecSeeder;
import com.friendlyeshop.account.testsupport.CsrfTestSupport;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude="
            + "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration"
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class AddressesShopSpecsAcceptanceTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private ShopSpecRepository shopSpecRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @MockitoSpyBean
    private ShopSpecSeeder shopSpecSeeder;

    private CsrfTestSupport csrf;

    @BeforeEach
    void cleanDatabase() throws Exception {
        addressRepository.deleteAll();
        shopSpecRepository.deleteAll();
        shopRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM spring_session");
        accountRepository.deleteAll();
        csrf = CsrfTestSupport.fetch(mockMvc);
    }

    @Test
    void authenticatedAccountCreatesEditsListsAndDeletesOwnAddresses() throws Exception {
        Account owner = seedAccount("address-owner@example.com");
        Cookie cookie = seedSession(owner);

        MvcResult firstCreate = mockMvc.perform(post("/accounts/addresses")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressBody("  Casa  ", "  Av. Siempre Viva  ", " 742 ",
                                " Springfield ", " 1234 ", " Buenos Aires ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.label").value("Casa"))
                .andExpect(jsonPath("$.street").value("Av. Siempre Viva"))
                .andExpect(jsonPath("$.number").value("742"))
                .andExpect(jsonPath("$.locality").value("Springfield"))
                .andExpect(jsonPath("$.postalCode").value("1234"))
                .andExpect(jsonPath("$.province").value("Buenos Aires"))
                .andReturn();
        String firstId = jsonId(firstCreate);

        Thread.sleep(2);
        MvcResult secondCreate = mockMvc.perform(post("/accounts/addresses")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressBody("   ", "Calle Sin Etiqueta", "1",
                                "Rosario", "2000", "Santa Fe")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.label").doesNotExist())
                .andExpect(jsonPath("$.street").value("Calle Sin Etiqueta"))
                .andReturn();
        String secondId = jsonId(secondCreate);

        mockMvc.perform(get("/accounts/addresses").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(secondId))
                .andExpect(jsonPath("$[0].label").doesNotExist())
                .andExpect(jsonPath("$[1].id").value(firstId))
                .andExpect(jsonPath("$[1].label").value("Casa"));

        mockMvc.perform(put("/accounts/addresses/{addressId}", firstId)
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"label":null,"street":"Nueva Calle","number":"99",
                                 "locality":"Córdoba","postalCode":"5000","province":"Córdoba"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.label").doesNotExist())
                .andExpect(jsonPath("$.street").value("Nueva Calle"))
                .andExpect(jsonPath("$.number").value("99"))
                .andExpect(jsonPath("$.locality").value("Córdoba"))
                .andExpect(jsonPath("$.postalCode").value("5000"));

        mockMvc.perform(post("/accounts/addresses")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressBody("Casa", "   ", "742", "Springfield", "1234", "Buenos Aires")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("La calle es obligatoria."));

        mockMvc.perform(put("/accounts/addresses/{addressId}", firstId)
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressBody("Casa", "Calle", "742", "Springfield", "12", "Buenos Aires")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/accounts/addresses").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].street").value("Nueva Calle"));

        mockMvc.perform(delete("/accounts/addresses/{addressId}", secondId)
                        .cookie(cookie)
                        .with(csrf.postProcessor()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/accounts/addresses").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(firstId));

        mockMvc.perform(put("/accounts/addresses/{addressId}", secondId)
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressBody("Casa", "Calle", "1", "Localidad", "123", "Provincia")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ADDRESS_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La dirección no existe."));

        mockMvc.perform(delete("/accounts/addresses/{addressId}", secondId)
                        .cookie(cookie)
                        .with(csrf.postProcessor()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ADDRESS_NOT_FOUND"));
    }

    @Test
    void addressesRequireSessionAndAnotherAccountCannotSeeEditOrDeleteThem() throws Exception {
        Account owner = seedAccount("address-owner-2@example.com");
        Cookie ownerCookie = seedSession(owner);
        MvcResult created = mockMvc.perform(post("/accounts/addresses")
                        .cookie(ownerCookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressBody("Casa", "Av. Siempre Viva", "742",
                                "Springfield", "1234", "Buenos Aires")))
                .andExpect(status().isCreated())
                .andReturn();
        String ownerAddressId = jsonId(created);

        mockMvc.perform(get("/accounts/addresses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        mockMvc.perform(post("/accounts/addresses")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressBody("Casa", "Av. Siempre Viva", "742",
                                "Springfield", "1234", "Buenos Aires")))
                .andExpect(status().isUnauthorized());

        Account other = seedAccount("address-other-2@example.com");
        Cookie otherCookie = seedSession(other);
        mockMvc.perform(get("/accounts/addresses").cookie(otherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(put("/accounts/addresses/{addressId}", ownerAddressId)
                        .cookie(otherCookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressBody("Robada", "Otra", "1", "Otra", "999", "Otra")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ADDRESS_NOT_FOUND"));

        mockMvc.perform(delete("/accounts/addresses/{addressId}", ownerAddressId)
                        .cookie(otherCookie)
                        .with(csrf.postProcessor()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ADDRESS_NOT_FOUND"));

        mockMvc.perform(get("/accounts/addresses").cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].label").value("Casa"))
                .andExpect(jsonPath("$[0].street").value("Av. Siempre Viva"));

        Address stored = addressRepository.findById(java.util.UUID.fromString(ownerAddressId))
                .orElseThrow();
        assertThat(stored.getAccountId()).isEqualTo(owner.getId());
        assertThat(stored.getLabel()).isEqualTo("Casa");
    }

    @Test
    void newShopSeedsSingleSpecAndSellerUpdatesOnlyTheThreeValues() throws Exception {
        Account seller = seedAccount("shop-spec-seller@example.com");
        Cookie cookie = seedSession(seller);

        mockMvc.perform(shopForm(cookie, "Tienda de Ada"))
                .andExpect(status().isOk());

        Shop shop = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        assertThat(shopSpecRepository.count()).isEqualTo(1);
        ShopSpec seeded = shopSpecRepository.findByShopId(shop.getId()).orElseThrow();
        assertThat(seeded.getWhatsappPhone()).isNull();
        assertThat(seeded.getContactEmail()).isEqualTo("shop-spec-seller@example.com");
        assertThat(seeded.getContactMethod()).isEqualTo(ContactMethod.EMAIL);
        String specId = seeded.getId().toString();

        mockMvc.perform(get("/accounts/shop-specs").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(specId))
                .andExpect(jsonPath("$.shopId").value(shop.getId().toString()))
                .andExpect(jsonPath("$.whatsappPhone").doesNotExist())
                .andExpect(jsonPath("$.contactEmail").value("shop-spec-seller@example.com"))
                .andExpect(jsonPath("$.contactMethod").value("email"))
                .andExpect(jsonPath("$.label").doesNotExist())
                .andExpect(jsonPath("$.extras").doesNotExist());

        mockMvc.perform(put("/accounts/shop-specs")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shopSpecBody(" +5491123456789 ", " Sales@Example.COM ", "whatsapp")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(specId))
                .andExpect(jsonPath("$.shopId").value(shop.getId().toString()))
                .andExpect(jsonPath("$.whatsappPhone").value("+5491123456789"))
                .andExpect(jsonPath("$.contactEmail").value("Sales@Example.COM"))
                .andExpect(jsonPath("$.contactMethod").value("whatsapp"));

        ShopSpec updated = shopSpecRepository.findByShopId(shop.getId()).orElseThrow();
        assertThat(updated.getId().toString()).isEqualTo(specId);
        assertThat(updated.getShopId()).isEqualTo(shop.getId());
        assertThat(updated.getWhatsappPhone()).isEqualTo("+5491123456789");
        assertThat(updated.getContactEmail()).isEqualTo("Sales@Example.COM");
        assertThat(updated.getContactMethod()).isEqualTo(ContactMethod.WHATSAPP);

        mockMvc.perform(put("/accounts/shop-specs")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shopSpecBody("   ", "owner@example.com", "email")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.whatsappPhone").doesNotExist())
                .andExpect(jsonPath("$.contactEmail").value("owner@example.com"))
                .andExpect(jsonPath("$.contactMethod").value("email"));
        assertThat(shopSpecRepository.findByShopId(shop.getId()).orElseThrow().getWhatsappPhone()).isNull();

        mockMvc.perform(shopForm(cookie, "Tienda renombrada")
                        .param("description", "Actualizada"))
                .andExpect(status().isOk());
        assertThat(shopSpecRepository.count()).isEqualTo(1);
        ShopSpec afterShopUpdate = shopSpecRepository.findByShopId(shop.getId()).orElseThrow();
        assertThat(afterShopUpdate.getContactEmail()).isEqualTo("owner@example.com");
    }

    @Test
    void shopSpecUpdateValidatesWhatsappEmailAndMethodWithoutChangingData() throws Exception {
        Account seller = seedAccount("shop-spec-validation@example.com");
        Cookie cookie = seedSession(seller);
        mockMvc.perform(shopForm(cookie, "Tienda"))
                .andExpect(status().isOk());
        Shop shop = shopRepository.findByAccountId(seller.getId()).orElseThrow();

        mockMvc.perform(put("/accounts/shop-specs")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shopSpecBody("+1234567", "owner@example.com", "whatsapp")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message")
                        .value("El teléfono de WhatsApp debe tener el formato internacional E.164."));

        mockMvc.perform(put("/accounts/shop-specs")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shopSpecBody(null, "not-an-email", "email")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        mockMvc.perform(put("/accounts/shop-specs")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shopSpecBody(null, "owner@example.com", "sms")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        ShopSpec unchanged = shopSpecRepository.findByShopId(shop.getId()).orElseThrow();
        assertThat(unchanged.getContactEmail()).isEqualTo("shop-spec-validation@example.com");
        assertThat(unchanged.getContactMethod()).isEqualTo(ContactMethod.EMAIL);
        assertThat(unchanged.getWhatsappPhone()).isNull();
    }

    @Test
    void ownShopSpecsRequireSessionAndReportMissingShop() throws Exception {
        mockMvc.perform(get("/accounts/shop-specs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        mockMvc.perform(put("/accounts/shop-specs")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shopSpecBody(null, "owner@example.com", "email")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));

        Account seller = seedAccount("shop-spec-no-shop@example.com");
        Cookie cookie = seedSession(seller);
        mockMvc.perform(get("/accounts/shop-specs").cookie(cookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Todavía no configuraste tu tienda."));
        mockMvc.perform(put("/accounts/shop-specs")
                        .cookie(cookie)
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shopSpecBody(null, "owner@example.com", "email")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Todavía no configuraste tu tienda."));
    }

    @Test
    void internalByAccountReadWorksWithoutSessionAndReportsNotFoundCases() throws Exception {
        Account seller = seedAccount("shop-spec-internal@example.com");
        Cookie cookie = seedSession(seller);
        mockMvc.perform(shopForm(cookie, "Tienda interna"))
                .andExpect(status().isOk());
        Shop shop = shopRepository.findByAccountId(seller.getId()).orElseThrow();
        ShopSpec before = shopSpecRepository.findByShopId(shop.getId()).orElseThrow();
        long countBefore = shopSpecRepository.count();

        MvcResult read = mockMvc.perform(get("/accounts/shop-specs/by-account/{accountId}", seller.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(before.getId().toString()))
                .andExpect(jsonPath("$.shopId").value(shop.getId().toString()))
                .andExpect(jsonPath("$.whatsappPhone").doesNotExist())
                .andExpect(jsonPath("$.contactEmail").value("shop-spec-internal@example.com"))
                .andExpect(jsonPath("$.contactMethod").value("email"))
                .andReturn();
        assertThat(read.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .noneMatch(value -> value.startsWith(AuthCookies.SESSION + "="));
        ShopSpec after = shopSpecRepository.findByShopId(shop.getId()).orElseThrow();
        assertThat(after.getContactEmail()).isEqualTo(before.getContactEmail());
        assertThat(after.getContactMethod()).isEqualTo(before.getContactMethod());
        assertThat(after.getWhatsappPhone()).isEqualTo(before.getWhatsappPhone());
        assertThat(shopSpecRepository.count()).isEqualTo(countBefore);

        mockMvc.perform(get("/accounts/shop-specs/by-account/{accountId}", java.util.UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La cuenta indicada no existe."));

        Account withoutShop = seedAccount("shop-spec-without-shop@example.com");
        mockMvc.perform(get("/accounts/shop-specs/by-account/{accountId}", withoutShop.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La tienda indicada no tiene configuración."));

        Account shopWithoutSpec = seedAccount("shop-spec-without-row@example.com");
        shopRepository.save(Shop.open(
                shopWithoutSpec.getId(),
                new ShopDetails("Tienda sin spec", null),
                ShopIdentityDetails.from("tienda-sin-spec", "Zz99"),
                Instant.now()));
        mockMvc.perform(get("/accounts/shop-specs/by-account/{accountId}", shopWithoutSpec.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La tienda indicada no tiene configuración."));
    }

    @Test
    void seederFailureRollsBackNewShopCreation() throws Exception {
        Account seller = seedAccount("shop-spec-rollback@example.com");
        Cookie cookie = seedSession(seller);
        doThrow(new IllegalStateException("seeder failed"))
                .when(shopSpecSeeder).seedForShop(any(java.util.UUID.class), anyString());

        assertThatThrownBy(() -> mockMvc.perform(shopForm(cookie, "Tienda fallida")))
                .isInstanceOf(Exception.class);

        assertThat(shopRepository.findByAccountId(seller.getId())).isEmpty();
        assertThat(shopSpecRepository.count()).isZero();
    }

    @Test
    void listsOwnAddressesWithoutMaximumInCreationDescendingOrder() throws Exception {
        Account owner = seedAccount("address-many@example.com");
        Cookie cookie = seedSession(owner);
        Instant base = Instant.parse("2026-09-26T12:00:00Z");
        for (int index = 0; index < 30; index++) {
            addressRepository.save(Address.open(
                    owner.getId(),
                    new AddressDetails("Dirección " + index, "Calle", String.valueOf(index),
                            "Localidad", "1234", "Provincia"),
                    base.plusSeconds(index)));
        }

        mockMvc.perform(get("/accounts/addresses").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(30))
                .andExpect(jsonPath("$[0].label").value("Dirección 29"))
                .andExpect(jsonPath("$[29].label").value("Dirección 0"));
    }

    private Account seedAccount(String email) {
        Instant now = Instant.now();
        Account account = Account.openManual(
                email, passwordEncoder.encode("password123"), "Address", "User", now);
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

    private MockMultipartHttpServletRequestBuilder shopForm(Cookie cookie, String name) {
        return multipart(HttpMethod.PUT, "/accounts/shop")
                .cookie(cookie)
                .with(csrf.postProcessor())
                .param("name", name)
                .param("headerBackground", "#111111")
                .param("background", "#222222")
                .param("primary", "#333333")
                .param("highlight", "#444444")
                .param("card", "#555555");
    }

    private static String shopSpecBody(String whatsappPhone, String contactEmail, String contactMethod) {
        return """
                {"whatsappPhone":%s,"contactEmail":"%s","contactMethod":"%s"}
                """.formatted(jsonStringOrNull(whatsappPhone), contactEmail, contactMethod);
    }

    private static String jsonId(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        int marker = body.indexOf("\"id\":\"");
        int start = marker + "\"id\":\"".length();
        int end = body.indexOf('"', start);
        return body.substring(start, end);
    }

    private static String addressBody(
            String label, String street, String number, String locality, String postalCode, String province) {
        return """
                {"label":%s,"street":"%s","number":"%s","locality":"%s",
                 "postalCode":"%s","province":"%s"}
                """.formatted(jsonStringOrNull(label), street, number, locality, postalCode, province);
    }

    private static String jsonStringOrNull(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }
}
