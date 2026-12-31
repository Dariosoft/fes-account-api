package com.friendlyeshop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.constants.AuthCookies;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.repository.AccountRepository;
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
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude="
            + "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration"
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class SecurityIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ClientRegistrationRepository clientRegistrationRepository;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM spring_session");
        accountRepository.deleteAll();
    }

    @Test
    void protectedShopEndpointsReturnJson401WithoutAuthentication() throws Exception {
        mockMvc.perform(get("/accounts/shop"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"))
                .andExpect(jsonPath("$.message")
                        .value("Necesitás iniciar sesión para administrar tu tienda."));

        CsrfTestSupport csrf = CsrfTestSupport.fetch(mockMvc);
        mockMvc.perform(multipart(HttpMethod.PUT, "/accounts/shop").with(csrf.postProcessor()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
    }

    @Test
    void addressesAndOwnShopSpecsRequireSessionWhileByAccountReadIsPublic() throws Exception {
        CsrfTestSupport csrf = CsrfTestSupport.fetch(mockMvc);
        mockMvc.perform(get("/accounts/addresses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        mockMvc.perform(get("/accounts/shop-specs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/accounts/shop-specs")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"whatsappPhone\":null,\"contactEmail\":\"owner@example.com\","
                                + "\"contactMethod\":\"email\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));

        mockMvc.perform(get("/accounts/shop-specs/by-account/{accountId}", java.util.UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"));
    }

    @Test
    void csrfCookieIsReadableAndLogoutRequiresValidToken() throws Exception {
        MvcResult session = mockMvc.perform(get("/accounts/session"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(session.getResponse().getContentAsString()).isEqualTo("{\"authenticated\":false}");
        assertThat(session.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .noneMatch(value -> value.startsWith(AuthCookies.SESSION + "="));
        String csrfSetCookie = setCookie(session, AuthCookies.CSRF);
        assertThat(csrfSetCookie)
                .contains("Domain=.example.test")
                .contains("Path=/")
                .contains("SameSite=Lax")
                .doesNotContain("HttpOnly")
                .doesNotContain("Secure");
        String token = valueOf(csrfSetCookie);

        mockMvc.perform(post("/accounts/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("CSRF_INVALID"))
                .andExpect(jsonPath("$.message")
                        .value("La solicitud no es válida. Recargá la página e intentá de nuevo."));

        mockMvc.perform(post("/accounts/logout")
                        .cookie(new Cookie(AuthCookies.CSRF, token))
                        .header(AuthCookies.CSRF_HEADER, "invalid-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("CSRF_INVALID"));

        MvcResult logout = mockMvc.perform(post("/accounts/logout")
                        .cookie(new Cookie(AuthCookies.CSRF, token))
                        .header(AuthCookies.CSRF_HEADER, token))
                .andExpect(status().isNoContent())
                .andReturn();
        List<String> logoutCookies = logout.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(logoutCookies).anyMatch(value -> value.startsWith("fes_session=") && value.contains("Max-Age=0"));
        assertThat(logoutCookies).anyMatch(value -> value.startsWith("XSRF-TOKEN=") && value.contains("Max-Age=0"));

        mockMvc.perform(post("/accounts/logout")
                        .cookie(new Cookie(AuthCookies.CSRF, token))
                        .header(AuthCookies.CSRF_HEADER, token))
                .andExpect(status().isNoContent());
    }

    @Test
    void sessionCookieConfigAndSharedSessionsAcrossBrowsers() throws Exception {
        seedManualAccount("ada@example.com");

        MvcResult firstLogin = login("ada@example.com", "password123");
        String sessionSetCookie = setCookie(firstLogin, AuthCookies.SESSION);
        assertThat(sessionSetCookie)
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .contains("Path=/")
                .contains("Domain=.example.test")
                .contains("Max-Age=2592000")
                .doesNotContain("Secure");
        Cookie firstCookie = new Cookie(AuthCookies.SESSION, valueOf(sessionSetCookie));
        assertThat(sessionCount()).isEqualTo(1);

        mockMvc.perform(get("/accounts/session").cookie(firstCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"));

        MvcResult secondLogin = login("ada@example.com", "password123");
        Cookie secondCookie = new Cookie(
                AuthCookies.SESSION, valueOf(setCookie(secondLogin, AuthCookies.SESSION)));
        assertThat(secondCookie.getValue()).isNotEqualTo(firstCookie.getValue());
        assertThat(sessionCount()).isEqualTo(2);

        CsrfTestSupport csrf = CsrfTestSupport.fetch(mockMvc);
        mockMvc.perform(post("/accounts/logout").with(csrf.postProcessor()).cookie(firstCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/accounts/session").cookie(firstCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(false));
        mockMvc.perform(get("/accounts/session").cookie(secondCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true));
    }

    @Test
    void corsAllowsConfiguredOriginsAndPreflightWithoutCsrf() throws Exception {
        mockMvc.perform(options("/accounts/shop")
                        .header(HttpHeaders.ORIGIN, "http://store.example.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type, x-xsrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://store.example.test"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("PUT")))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("DELETE")));

        mockMvc.perform(options("/accounts/shop")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        mockMvc.perform(get("/accounts/session")
                        .header(HttpHeaders.ORIGIN, "http://panel.example.test"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://panel.example.test"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void googleClientRegistrationUsesStandardEndpointsAndExactCallback() {
        ClientRegistration registration = clientRegistrationRepository.findByRegistrationId("google");

        assertThat(registration).isNotNull();
        assertThat(registration.getClientId()).isEqualTo("test-client-id");
        assertThat(registration.getClientSecret()).isEqualTo("test-client-secret");
        assertThat(registration.getRedirectUri())
                .isEqualTo("http://api.example.test/accounts/login/google/callback");
        assertThat(registration.getScopes()).containsExactlyInAnyOrder("openid", "profile", "email");
        assertThat(registration.getProviderDetails().getAuthorizationUri())
                .isEqualTo("https://accounts.google.com/o/oauth2/v2/auth");
        assertThat(registration.getProviderDetails().getTokenUri())
                .isEqualTo("https://oauth2.googleapis.com/token");
        assertThat(registration.getProviderDetails().getUserInfoEndpoint().getUri())
                .isEqualTo("https://openidconnect.googleapis.com/v1/userinfo");
        assertThat(registration.getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName())
                .isEqualTo("sub");
    }

    @Test
    void googleStartValidatesReturnToAndRedirectsToGoogle() throws Exception {
        mockMvc.perform(get("/accounts/login/google"))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

        mockMvc.perform(get("/accounts/login/google").param("return_to", "http://evil.example"))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

        MvcResult start = mockMvc.perform(
                        get("/accounts/login/google").param("return_to", "http://store.example.test"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("https://accounts.google.com/")))
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("client_id=test-client-id")))
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("redirect_uri=")))
                .andReturn();
        assertThat(start.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .anyMatch(value -> value.startsWith("fes_session="));
    }

    private MvcResult login(String email, String password) throws Exception {
        CsrfTestSupport csrf = CsrfTestSupport.fetch(mockMvc);
        MvcResult result = mockMvc.perform(post("/accounts/login").with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return result;
    }

    private void seedManualAccount(String email) {
        Instant now = Instant.now();
        Account account = Account.openManual(
                email, passwordEncoder.encode("password123"), "Ada", "Lovelace", now);
        account.verifyEmail(now);
        accountRepository.save(account);
    }

    private static String setCookie(MvcResult result, String name) {
        List<String> headers = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        return headers.stream()
                .filter(value -> value.startsWith(name + "="))
                .findFirst()
                .orElseThrow();
    }

    private static String valueOf(String setCookie) {
        int start = setCookie.indexOf('=') + 1;
        int end = setCookie.indexOf(';', start);
        return setCookie.substring(start, end);
    }

    private long sessionCount() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM spring_session", Long.class);
        return count == null ? 0 : count;
    }
}
