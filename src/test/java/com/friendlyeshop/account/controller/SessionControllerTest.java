package com.friendlyeshop.account.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.security.AccountUserDetailsService;
import com.friendlyeshop.account.service.GoogleLoginService;
import com.friendlyeshop.account.testsupport.SecurityWebTestConfig;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = SessionController.class)
@Import(SecurityWebTestConfig.class)
class SessionControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountUserDetailsService accountUserDetailsService;

    @MockitoBean
    private GoogleLoginService googleLoginService;

    @Test
    void sessionReturnsAnonymousWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/accounts/session"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString(
                        "XSRF-TOKEN=")))
                .andExpect(jsonPath("$.authenticated").value(false));
    }

    @Test
    void sessionReturnsAccountWhenAuthenticated() throws Exception {
        UUID accountId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        mockMvc.perform(get("/accounts/session").with(authentication(accountAuthentication(accountId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.id").value(accountId.toString()))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"))
                .andExpect(jsonPath("$.phone").doesNotExist());
    }

    private static Authentication accountAuthentication(UUID accountId) {
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(accountId);
        when(account.getEmail()).thenReturn("ada@example.com");
        when(account.composeName()).thenReturn("Ada Lovelace");
        when(account.getPasswordHash()).thenReturn("hash");
        when(account.isEmailVerified()).thenReturn(true);
        when(account.getRole()).thenReturn("USER");
        AccountUserDetails principal = AccountUserDetails.from(account);
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
