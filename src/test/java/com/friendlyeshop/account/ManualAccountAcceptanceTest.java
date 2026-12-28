package com.friendlyeshop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.constants.AuthCookies;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.messaging.outbox.EmailOutboxWriter;
import com.friendlyeshop.account.messaging.outbox.OutboxRelay;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailMessage;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.AccountToken;
import com.friendlyeshop.account.model.EmailOutbox;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.AccountTokenRepository;
import com.friendlyeshop.account.repository.EmailOutboxRepository;
import com.friendlyeshop.account.testsupport.CsrfTestSupport;
import com.friendlyeshop.account.testsupport.GoogleAuthProbeConfig;
import jakarta.servlet.http.Cookie;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude="
            + "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration"
})
@AutoConfigureMockMvc
@Import(GoogleAuthProbeConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class ManualAccountAcceptanceTest {
    private static final String STORE = "http://store.example.test";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountTokenRepository accountTokenRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EmailOutboxRepository emailOutboxRepository;

    @Autowired
    private OutboxRelay outboxRelay;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @MockitoSpyBean
    private EmailOutboxWriter emailOutboxWriter;

    private final Map<UUID, AccountEmailMessage> publishedMessages = new LinkedHashMap<>();

    private CsrfTestSupport csrf;

    @BeforeEach
    void setUp() throws Exception {
        publishedMessages.clear();
        emailOutboxRepository.deleteAll();
        accountTokenRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM spring_session");
        accountRepository.deleteAll();
        doAnswer(invocation -> {
            AccountEmailMessage message = invocation.getArgument(2, AccountEmailMessage.class);
            synchronized (publishedMessages) {
                publishedMessages.putIfAbsent(message.messageId(), message);
            }
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));
        csrf = CsrfTestSupport.fetch(mockMvc);
    }

    @Test
    void registerVerifyLogoutLoginManualAndComposedNameFlow() throws Exception {
        register("  Ada@Example.COM ", "Ada", "Lovelace");
        Account account = accountRepository.findByEmail("ada@example.com").orElseThrow();
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        assertThat(account.isEmailVerified()).isFalse();
        assertThat(account.getGoogleSub()).isNull();
        assertThat(account.getPasswordHash()).isNotEqualTo("password123");
        assertThat(encoder.matches("password123", account.getPasswordHash())).isTrue();

        mockMvc.perform(post("/accounts/login")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("ada@example.com", "password123")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("EMAIL_NOT_VERIFIED"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        List<EmailOutbox> outboxes = outboxesFor("ada@example.com", EmailTemplate.ACCOUNT_VERIFICATION);
        assertThat(outboxes).hasSize(1);
        EmailOutbox outbox = outboxes.get(0);
        assertThat(outbox.getRoutingKey()).isEqualTo("account.email");
        assertThat(outbox.getExpiresInMinutes()).isEqualTo(15);
        assertThat(outbox.getRecipientName()).isEqualTo("Ada Lovelace");

        String verifyActionUrl = awaitPublishedActionUrl(
                "ada@example.com", EmailTemplate.ACCOUNT_VERIFICATION, 1);
        assertThat(verifyActionUrl).startsWith(STORE + "/auth/verify-email?token=");
        EmailOutbox publishedOutbox = emailOutboxRepository.findById(outbox.getId()).orElseThrow();
        assertThat(publishedOutbox.getPublishedAt()).isNotNull();
        assertThat(publishedOutbox.getActionUrl()).isNull();

        String token = tokenFrom(verifyActionUrl);
        MvcResult verifyResult = mockMvc.perform(post("/accounts/verify-email")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tokenBody(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.return_to").value(STORE))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString("fes_session=")))
                .andReturn();
        String sessionId = extractSessionId(verifyResult);
        assertThat(accountRepository.findById(account.getId()).orElseThrow().isEmailVerified()).isTrue();
        List<AccountToken> tokens = accountTokenRepository.findAll();
        assertThat(tokens).hasSize(1);
        assertThat(tokens.get(0).getUsedAt()).isNotNull();

        mockMvc.perform(get("/accounts/session").cookie(sessionCookie(sessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"));

        mockMvc.perform(post("/accounts/logout").with(csrf.postProcessor()).cookie(sessionCookie(sessionId)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/accounts/session").cookie(sessionCookie(sessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(false));

        MvcResult loginResult = mockMvc.perform(post("/accounts/login")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("  ADA@EXAMPLE.COM ", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString("fes_session=")))
                .andReturn();
        String loginSessionId = extractSessionId(loginResult);
        assertThat(loginSessionId).isNotEqualTo(sessionId);
        mockMvc.perform(get("/accounts/session").cookie(sessionCookie(loginSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"));
    }

    @Test
    void resendInvalidatesPreviousVerificationTokenAndNeutralResponses() throws Exception {
        register("resend@example.com", "Ada", "Lovelace");
        String firstUrl = awaitPublishedActionUrl(
                "resend@example.com", EmailTemplate.ACCOUNT_VERIFICATION, 1);
        String firstToken = tokenFrom(firstUrl);

        mockMvc.perform(post("/accounts/verify-email/resend")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\" Resend@Example.COM \",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        String secondUrl = awaitPublishedActionUrl(
                "resend@example.com", EmailTemplate.ACCOUNT_VERIFICATION, 2);
        String secondToken = tokenFrom(secondUrl);
        assertThat(secondToken).isNotEqualTo(firstToken);

        mockMvc.perform(post("/accounts/verify-email")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tokenBody(firstToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_TOKEN"))
                .andExpect(jsonPath("$.message").value("El enlace no es válido o ya fue usado."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        Account account = accountRepository.findByEmail("resend@example.com").orElseThrow();
        assertThat(account.isEmailVerified()).isFalse();
        assertThat(sessionCount()).isZero();

        mockMvc.perform(post("/accounts/verify-email")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tokenBody(secondToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.return_to").value(STORE))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString("fes_session=")));
        List<AccountToken> tokens = accountTokenRepository.findAll();
        assertThat(tokens).hasSize(2);
        assertThat(tokens).anySatisfy(token -> assertThat(token.getInvalidatedAt()).isNotNull());
        assertThat(tokens).anySatisfy(token -> assertThat(token.getUsedAt()).isNotNull());

        long outboxCount = emailOutboxRepository.count();
        long tokenCount = accountTokenRepository.count();
        mockMvc.perform(post("/accounts/verify-email/resend")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"missing@example.com\",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));
        mockMvc.perform(post("/accounts/verify-email/resend")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"resend@example.com\",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));
        assertThat(emailOutboxRepository.count()).isEqualTo(outboxCount);
        assertThat(accountTokenRepository.count()).isEqualTo(tokenCount);
    }

    @Test
    void passwordRecoveryResetsManualAccountAndUnknownEmailReturns404() throws Exception {
        register("manual@example.com", "Manual", "User");
        mockMvc.perform(post("/accounts/password/forgot")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\" Manual@Example.COM \",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        List<EmailOutbox> resetOutboxes = outboxesFor("manual@example.com", EmailTemplate.PASSWORD_RESET);
        assertThat(resetOutboxes).hasSize(1);
        assertThat(resetOutboxes.get(0).getExpiresInMinutes()).isEqualTo(15);
        assertThat(resetOutboxes.get(0).getRecipientName()).isEqualTo("Manual User");

        String resetUrl = awaitPublishedActionUrl(
                "manual@example.com", EmailTemplate.PASSWORD_RESET, 1);
        assertThat(resetUrl).startsWith(STORE + "/auth/reset-password?token=");
        String token = tokenFrom(resetUrl);
        MvcResult resetResult = mockMvc.perform(post("/accounts/password/reset")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetBody(token, "new-password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.return_to").value(STORE))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString("fes_session=")))
                .andReturn();
        String sessionId = extractSessionId(resetResult);
        Account account = accountRepository.findByEmail("manual@example.com").orElseThrow();
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        assertThat(account.isEmailVerified()).isTrue();
        assertThat(encoder.matches("new-password123", account.getPasswordHash())).isTrue();
        assertThat(encoder.matches("password123", account.getPasswordHash())).isFalse();
        List<AccountToken> tokens = accountTokenRepository.findAll();
        assertThat(tokens).anySatisfy(tokenEntity -> assertThat(tokenEntity.getUsedAt()).isNotNull());

        mockMvc.perform(post("/accounts/login")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("manual@example.com", "password123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mockMvc.perform(post("/accounts/login")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("manual@example.com", "new-password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Manual User"));
        mockMvc.perform(get("/accounts/session").cookie(sessionCookie(sessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.name").value("Manual User"));

        long outboxCount = emailOutboxRepository.count();
        long tokenCount = accountTokenRepository.count();
        mockMvc.perform(post("/accounts/password/forgot")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"missing@example.com\",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No existe una cuenta con ese email."));
        assertThat(emailOutboxRepository.count()).isEqualTo(outboxCount);
        assertThat(accountTokenRepository.count()).isEqualTo(tokenCount);
    }

    @Test
    void passwordRecoveryAllowsGoogleAccountToSetPassword() throws Exception {
        Account google = accountRepository.save(Account.openGoogle(
                "google-sub", "google@example.com", "Google User", Instant.now()));
        mockMvc.perform(post("/accounts/password/forgot")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"google@example.com\",\"return_to\":\"" + STORE + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));

        String resetUrl = awaitPublishedActionUrl(
                "google@example.com", EmailTemplate.PASSWORD_RESET, 1);
        assertThat(resetUrl).startsWith(STORE + "/auth/reset-password?token=");
        String token = tokenFrom(resetUrl);
        MvcResult resetResult = mockMvc.perform(post("/accounts/password/reset")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetBody(token, "google-password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.return_to").value(STORE))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString("fes_session=")))
                .andReturn();
        Account updated = accountRepository.findById(google.getId()).orElseThrow();
        assertThat(updated.getGoogleSub()).isEqualTo("google-sub");
        assertThat(updated.isEmailVerified()).isTrue();
        assertThat(new BCryptPasswordEncoder().matches("google-password123", updated.getPasswordHash()))
                .isTrue();
        mockMvc.perform(post("/accounts/login")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("google@example.com", "google-password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.name").value("Google User"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.containsString("fes_session=")));
        mockMvc.perform(get("/accounts/session").cookie(sessionCookie(extractSessionId(resetResult))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.name").value("Google User"));
    }

    @Test
    void googleLoginLinksManualAccountAndReusesGoogleSubject() throws Exception {
        register("link@example.com", "Link", "User");

        Cookie firstSession = googleLogin("google-link-sub", " LINK@Example.COM ", "Google Name");
        Account linked = accountRepository.findByEmail("link@example.com").orElseThrow();
        assertThat(linked.getGoogleSub()).isEqualTo("google-link-sub");
        assertThat(linked.isEmailVerified()).isTrue();
        assertThat(linked.getFirstName()).isEqualTo("Link");
        assertThat(linked.getLastName()).isEqualTo("User");
        assertThat(accountRepository.count()).isEqualTo(1);
        mockMvc.perform(get("/accounts/session").cookie(firstSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.email").value("link@example.com"))
                .andExpect(jsonPath("$.name").value("Link User"));

        Cookie secondSession = googleLogin("google-link-sub", "other@example.com", "Other Name");
        Account reused = accountRepository.findById(linked.getId()).orElseThrow();
        assertThat(reused.getEmail()).isEqualTo("link@example.com");
        assertThat(reused.getFirstName()).isEqualTo("Link");
        assertThat(accountRepository.findByEmail("other@example.com")).isEmpty();
        assertThat(accountRepository.count()).isEqualTo(1);
        assertThat(firstSession.getValue()).isNotEqualTo(secondSession.getValue());
        mockMvc.perform(get("/accounts/session").cookie(firstSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true));
    }

    private Cookie googleLogin(String sub, String email, String name) throws Exception {
        MvcResult start = mockMvc.perform(get("/accounts/login/google").param("return_to", STORE))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, Matchers.containsString("accounts.google.com")))
                .andReturn();
        Cookie pending = sessionCookieFrom(start);
        MvcResult success = mockMvc.perform(post("/test/google-auth-success")
                        .with(csrf.postProcessor())
                        .cookie(pending)
                        .param("sub", sub)
                        .param("email", email)
                        .param("name", name))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, STORE))
                .andReturn();
        return sessionCookieFrom(success);
    }

    private Cookie sessionCookieFrom(MvcResult result) {
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(value -> value.startsWith(AuthCookies.SESSION + "="))
                .findFirst()
                .map(value -> new Cookie(AuthCookies.SESSION, cookieValue(value)))
                .orElseThrow();
    }

    @Test
    void outboxPersistenceFailureRollsBackRegistrationAndReturns503() throws Exception {
        doThrow(new OutboxUnavailableException(new RuntimeException("database down")))
                .when(emailOutboxWriter).enqueue(any(), any(), any(), any());

        mockMvc.perform(post("/accounts/register")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("rollback@example.com", "Roll", "Back")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("OUTBOX_UNAVAILABLE"))
                .andExpect(jsonPath("$.message")
                        .value("No se pudo registrar la solicitud de correo. Intentá nuevamente."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        assertThat(accountRepository.findByEmail("rollback@example.com")).isEmpty();
        assertThat(accountTokenRepository.count()).isZero();
        assertThat(emailOutboxRepository.count()).isZero();
        assertThat(sessionCount()).isZero();
    }

    private void register(String email, String firstName, String lastName) throws Exception {
        mockMvc.perform(post("/accounts/register")
                        .with(csrf.postProcessor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email, firstName, lastName)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.return_to").value(STORE))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    private static String registerBody(String email, String firstName, String lastName) {
        return """
                {"email":"%s","password":"password123","firstName":"%s","lastName":"%s",
                 "phone":"+54 11","return_to":"%s"}
                """.formatted(email, firstName, lastName, STORE);
    }

    private static String loginBody(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private static String tokenBody(String token) {
        return "{\"token\":\"" + token + "\"}";
    }

    private static String resetBody(String token, String password) {
        return "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}";
    }

    private List<EmailOutbox> outboxesFor(String email, EmailTemplate template) {
        return emailOutboxRepository.findAll().stream()
                .filter(outbox -> outbox.getToEmail().equals(email))
                .filter(outbox -> outbox.getTemplate() == template)
                .toList();
    }

    private String awaitPublishedActionUrl(String email, EmailTemplate template, int expectedCount)
            throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            outboxRelay.publishPending();
            List<AccountEmailMessage> matching;
            synchronized (publishedMessages) {
                matching = new ArrayList<>(publishedMessages.values()).stream()
                        .filter(message -> message.to().equals(email))
                        .filter(message -> message.template() == template)
                        .toList();
            }
            if (matching.size() >= expectedCount) {
                return matching.get(expectedCount - 1).variables().actionUrl();
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Email was not published for " + email + " with " + template);
    }

    private static String tokenFrom(String actionUrl) {
        String token = UriComponentsBuilder.fromUriString(actionUrl)
                .build()
                .getQueryParams()
                .getFirst("token");
        return URLDecoder.decode(Objects.requireNonNull(token), StandardCharsets.UTF_8);
    }

    private static String extractSessionId(MvcResult result) {
        List<String> cookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        return cookies.stream()
                .filter(value -> value.startsWith(AuthCookies.SESSION + "="))
                .findFirst()
                .map(ManualAccountAcceptanceTest::cookieValue)
                .orElseThrow();
    }

    private static String cookieValue(String setCookie) {
        String prefix = AuthCookies.SESSION + "=";
        int start = setCookie.indexOf(prefix) + prefix.length();
        int end = setCookie.indexOf(';', start);
        return setCookie.substring(start, end);
    }

    private static Cookie sessionCookie(String sessionId) {
        return new Cookie(AuthCookies.SESSION, sessionId);
    }

    private long sessionCount() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM spring_session", Long.class);
        return count == null ? 0 : count;
    }
}
