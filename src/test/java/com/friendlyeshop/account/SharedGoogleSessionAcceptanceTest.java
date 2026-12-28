package com.friendlyeshop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.constants.AuthCookies;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.testsupport.CsrfTestSupport;
import com.friendlyeshop.account.testsupport.GoogleAuthProbeConfig;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
@Import(GoogleAuthProbeConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class SharedGoogleSessionAcceptanceTest {
    private static final String STORE = "http://store.example.test";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    private CsrfTestSupport csrf;

    @BeforeEach
    void cleanDatabase() throws Exception {
        jdbcTemplate.update("DELETE FROM spring_session");
        accountRepository.deleteAll();
        csrf = CsrfTestSupport.fetch(mockMvc);
    }

    @Test
    void uniqueAccountSharedSessionAndLogout() throws Exception {
        Cookie firstSession = googleLogin("shared-sub", "shared@example.com", "Shared");
        Cookie secondSession = googleLogin("shared-sub", "shared@example.com", "Shared");

        var account = accountRepository.findByGoogleSub("shared-sub").orElseThrow();
        assertThat(accountRepository.count()).isEqualTo(1);
        assertThat(account.getEmail()).isEqualTo("shared@example.com");
        assertThat(account.getFirstName()).isEqualTo("Shared");
        assertThat(account.getLastName()).isNull();
        assertThat(account.isEmailVerified()).isTrue();
        assertThat(firstSession.getValue()).isNotEqualTo(secondSession.getValue());
        assertThat(sessionCount()).isEqualTo(2);

        for (Cookie session : List.of(firstSession, secondSession)) {
            mockMvc.perform(get("/accounts/session")
                            .cookie(session)
                            .header(HttpHeaders.ORIGIN, "http://store.example.test")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.authenticated").value(true))
                    .andExpect(jsonPath("$.email").value("shared@example.com"))
                    .andExpect(jsonPath("$.name").value("Shared"));
        }

        mockMvc.perform(get("/accounts/session")
                        .cookie(firstSession)
                        .header(HttpHeaders.ORIGIN, "http://panel.example.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://panel.example.test"));

        MvcResult logout = mockMvc.perform(
                        post("/accounts/logout").with(csrf.postProcessor()).cookie(firstSession))
                .andExpect(status().isNoContent())
                .andReturn();
        List<String> logoutCookies = logout.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(logoutCookies).anyMatch(value -> value.startsWith("fes_session=") && value.contains("Max-Age=0"));
        assertThat(logoutCookies).anyMatch(value -> value.startsWith("XSRF-TOKEN=") && value.contains("Max-Age=0"));

        mockMvc.perform(get("/accounts/session").cookie(firstSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(false));

        mockMvc.perform(get("/accounts/session").cookie(secondSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true));

        mockMvc.perform(post("/accounts/logout").with(csrf.postProcessor()))
                .andExpect(status().isNoContent());
    }

    private Cookie googleLogin(String sub, String email, String name) throws Exception {
        MvcResult start = mockMvc.perform(get("/accounts/login/google").param("return_to", STORE))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, Matchers.containsString("accounts.google.com")))
                .andReturn();
        Cookie pending = sessionCookie(start);
        MvcResult success = mockMvc.perform(post("/test/google-auth-success")
                        .with(csrf.postProcessor())
                        .cookie(pending)
                        .param("sub", sub)
                        .param("email", email)
                        .param("name", name))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, STORE))
                .andReturn();
        Cookie session = sessionCookie(success);
        assertThat(session).isNotNull();
        return session;
    }

    private static Cookie sessionCookie(MvcResult result) {
        List<String> cookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        return cookies.stream()
                .filter(value -> value.startsWith(AuthCookies.SESSION + "="))
                .findFirst()
                .map(value -> new Cookie(AuthCookies.SESSION, cookieValue(value)))
                .orElse(null);
    }

    private static String cookieValue(String setCookie) {
        String prefix = AuthCookies.SESSION + "=";
        int start = setCookie.indexOf(prefix) + prefix.length();
        int end = setCookie.indexOf(';', start);
        return setCookie.substring(start, end);
    }

    private long sessionCount() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM spring_session", Long.class);
        return count == null ? 0 : count;
    }
}
