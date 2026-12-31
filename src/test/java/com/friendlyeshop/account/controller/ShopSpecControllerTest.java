package com.friendlyeshop.account.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.exception.InvalidShopSpecRequestException;
import com.friendlyeshop.account.exception.ShopNotFoundException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.in.ShopSpecDetails;
import com.friendlyeshop.account.model.dto.out.ShopSpecResponse;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.security.AccountUserDetailsService;
import com.friendlyeshop.account.service.GoogleLoginService;
import com.friendlyeshop.account.service.ShopService;
import com.friendlyeshop.account.service.ShopSpecService;
import com.friendlyeshop.account.testsupport.SecurityWebTestConfig;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {ShopSpecController.class, ShopController.class, SessionController.class})
@Import(SecurityWebTestConfig.class)
class ShopSpecControllerTest {
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final UUID SHOP_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final UUID SPEC_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    private static final String UPDATE_BODY = """
            {"whatsappPhone":" +5491123456789 ","contactEmail":" sales@example.com ",
             "contactMethod":"whatsapp"}
            """;

    private static final ShopSpecResponse SPEC = new ShopSpecResponse(
            SPEC_ID, SHOP_ID, null, "owner@example.com", "email");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShopSpecService shopSpecService;

    @MockitoBean
    private ShopService shopService;

    @MockitoBean
    private AccountUserDetailsService accountUserDetailsService;

    @MockitoBean
    private GoogleLoginService googleLoginService;

    @Test
    void getOwnReturnsSingleObjectWhenAuthenticated() throws Exception {
        when(shopSpecService.getOwn(ACCOUNT_ID)).thenReturn(SPEC);

        mockMvc.perform(get("/accounts/shop-specs").with(authentication(accountAuthentication())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(SPEC_ID.toString()))
                .andExpect(jsonPath("$.shopId").value(SHOP_ID.toString()))
                .andExpect(jsonPath("$.whatsappPhone").doesNotExist())
                .andExpect(jsonPath("$.contactEmail").value("owner@example.com"))
                .andExpect(jsonPath("$.contactMethod").value("email"))
                .andExpect(jsonPath("$.label").doesNotExist())
                .andExpect(jsonPath("$.extras").doesNotExist());
    }

    @Test
    void getOwnRequiresSessionWithoutCallingService() throws Exception {
        mockMvc.perform(get("/accounts/shop-specs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        verifyNoInteractions(shopSpecService);
    }

    @Test
    void getOwnMapsMissingShopTo404() throws Exception {
        when(shopSpecService.getOwn(ACCOUNT_ID)).thenThrow(ShopNotFoundException.ownShopMissing());

        mockMvc.perform(get("/accounts/shop-specs").with(authentication(accountAuthentication())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Todavía no configuraste tu tienda."));
    }

    @Test
    void putOwnReturnsUpdatedSingleObjectAndDelegatesBody() throws Exception {
        ShopSpecResponse updated = new ShopSpecResponse(
                SPEC_ID, SHOP_ID, "+5491123456789", "sales@example.com", "whatsapp");
        when(shopSpecService.saveOwn(eq(ACCOUNT_ID), any(ShopSpecDetails.class))).thenReturn(updated);

        mockMvc.perform(put("/accounts/shop-specs")
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(SPEC_ID.toString()))
                .andExpect(jsonPath("$.shopId").value(SHOP_ID.toString()))
                .andExpect(jsonPath("$.whatsappPhone").value("+5491123456789"))
                .andExpect(jsonPath("$.contactEmail").value("sales@example.com"))
                .andExpect(jsonPath("$.contactMethod").value("whatsapp"));

        ArgumentCaptor<ShopSpecDetails> captor = ArgumentCaptor.forClass(ShopSpecDetails.class);
        verify(shopSpecService).saveOwn(eq(ACCOUNT_ID), captor.capture());
        assertThat(captor.getValue()).isEqualTo(
                new ShopSpecDetails(" +5491123456789 ", " sales@example.com ", "whatsapp"));
    }

    @Test
    void putOwnRequiresSessionWithoutCallingService() throws Exception {
        mockMvc.perform(put("/accounts/shop-specs")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        verifyNoInteractions(shopSpecService);
    }

    @Test
    void putOwnMapsValidationErrorsTo400() throws Exception {
        when(shopSpecService.saveOwn(eq(ACCOUNT_ID), any(ShopSpecDetails.class)))
                .thenThrow(new InvalidShopSpecRequestException(
                        "El teléfono de WhatsApp debe tener el formato internacional E.164."));

        mockMvc.perform(put("/accounts/shop-specs")
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message")
                        .value("El teléfono de WhatsApp debe tener el formato internacional E.164."));
    }

    @Test
    void putOwnRejectsRowListsWithoutCallingService() throws Exception {
        mockMvc.perform(put("/accounts/shop-specs")
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"whatsappPhone\":null,\"contactEmail\":\"owner@example.com\","
                                + "\"contactMethod\":\"email\"}]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        verifyNoInteractions(shopSpecService);
    }

    @Test
    void putOwnMapsMissingShopTo404() throws Exception {
        when(shopSpecService.saveOwn(eq(ACCOUNT_ID), any(ShopSpecDetails.class)))
                .thenThrow(ShopNotFoundException.ownShopMissing());

        mockMvc.perform(put("/accounts/shop-specs")
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"));
    }

    @Test
    void getByAccountReturnsSingleObjectWithoutSession() throws Exception {
        when(shopSpecService.getByAccount(ACCOUNT_ID)).thenReturn(SPEC);

        mockMvc.perform(get("/accounts/shop-specs/by-account/{accountId}", ACCOUNT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(SPEC_ID.toString()))
                .andExpect(jsonPath("$.shopId").value(SHOP_ID.toString()))
                .andExpect(jsonPath("$.contactEmail").value("owner@example.com"))
                .andExpect(jsonPath("$.contactMethod").value("email"));
    }

    @Test
    void getByAccountMapsUnknownAccountAndMissingShopTo404() throws Exception {
        when(shopSpecService.getByAccount(ACCOUNT_ID)).thenThrow(ShopNotFoundException.accountMissing());
        mockMvc.perform(get("/accounts/shop-specs/by-account/{accountId}", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La cuenta indicada no existe."));

        UUID otherAccountId = UUID.fromString("44444444-4444-4444-4444-444444444444");
        when(shopSpecService.getByAccount(otherAccountId)).thenThrow(ShopNotFoundException.shopSpecsMissing());
        mockMvc.perform(get("/accounts/shop-specs/by-account/{accountId}", otherAccountId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("SHOP_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La tienda indicada no tiene configuración."));
    }

    @Test
    void existingShopAndSessionEndpointsKeepTheirSecurity() throws Exception {
        mockMvc.perform(get("/accounts/shop"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        verifyNoInteractions(shopService);

        mockMvc.perform(get("/accounts/session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(false));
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
