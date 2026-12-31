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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.exception.AddressNotFoundException;
import com.friendlyeshop.account.exception.InvalidAddressRequestException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import com.friendlyeshop.account.model.dto.out.AddressResponse;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.security.AccountUserDetailsService;
import com.friendlyeshop.account.service.AddressService;
import com.friendlyeshop.account.service.GoogleLoginService;
import com.friendlyeshop.account.testsupport.SecurityWebTestConfig;
import java.util.List;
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

@WebMvcTest(controllers = AddressController.class)
@Import(SecurityWebTestConfig.class)
class AddressControllerTest {
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final UUID ADDRESS_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final String ADDRESS_BODY = """
            {"label":"  Casa  ","street":"  Av. Siempre Viva  ","number":"  742  ",
             "locality":"  Springfield  ","postalCode":"  1234  ","province":"  Buenos Aires  "}
            """;

    private static final AddressResponse ADDRESS = new AddressResponse(
            ADDRESS_ID, "Casa", "Av. Siempre Viva", "742", "Springfield", "1234", "Buenos Aires");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AddressService addressService;

    @MockitoBean
    private AccountUserDetailsService accountUserDetailsService;

    @MockitoBean
    private GoogleLoginService googleLoginService;

    @Test
    void listOwnReturnsAddressesWhenAuthenticated() throws Exception {
        when(addressService.listOwn(ACCOUNT_ID)).thenReturn(List.of(ADDRESS));

        mockMvc.perform(get("/accounts/addresses").with(authentication(accountAuthentication())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(ADDRESS_ID.toString()))
                .andExpect(jsonPath("$[0].label").value("Casa"))
                .andExpect(jsonPath("$[0].street").value("Av. Siempre Viva"))
                .andExpect(jsonPath("$[0].number").value("742"))
                .andExpect(jsonPath("$[0].locality").value("Springfield"))
                .andExpect(jsonPath("$[0].postalCode").value("1234"))
                .andExpect(jsonPath("$[0].province").value("Buenos Aires"));
    }

    @Test
    void listOwnRequiresSessionWithoutCallingService() throws Exception {
        mockMvc.perform(get("/accounts/addresses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        verifyNoInteractions(addressService);
    }

    @Test
    void createReturns201AndDelegatesBodyToService() throws Exception {
        when(addressService.create(eq(ACCOUNT_ID), any(AddressDetails.class))).thenReturn(ADDRESS);

        mockMvc.perform(post("/accounts/addresses")
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ADDRESS_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(ADDRESS_ID.toString()))
                .andExpect(jsonPath("$.label").value("Casa"));

        ArgumentCaptor<AddressDetails> captor = ArgumentCaptor.forClass(AddressDetails.class);
        verify(addressService).create(eq(ACCOUNT_ID), captor.capture());
        AddressDetails details = captor.getValue();
        assertThat(details.label()).isEqualTo("  Casa  ");
        assertThat(details.street()).isEqualTo("  Av. Siempre Viva  ");
        assertThat(details.number()).isEqualTo("  742  ");
        assertThat(details.locality()).isEqualTo("  Springfield  ");
        assertThat(details.postalCode()).isEqualTo("  1234  ");
        assertThat(details.province()).isEqualTo("  Buenos Aires  ");
    }

    @Test
    void createMapsValidationErrorTo400() throws Exception {
        when(addressService.create(eq(ACCOUNT_ID), any(AddressDetails.class)))
                .thenThrow(new InvalidAddressRequestException("La calle es obligatoria."));

        mockMvc.perform(post("/accounts/addresses")
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ADDRESS_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("La calle es obligatoria."));
    }

    @Test
    void createRequiresSessionWithoutCallingService() throws Exception {
        mockMvc.perform(post("/accounts/addresses")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ADDRESS_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("AUTH_REQUIRED"));
        verifyNoInteractions(addressService);
    }

    @Test
    void updateReturns200AndDelegatesPathAndBody() throws Exception {
        when(addressService.update(eq(ACCOUNT_ID), eq(ADDRESS_ID), any(AddressDetails.class)))
                .thenReturn(ADDRESS);

        mockMvc.perform(put("/accounts/addresses/{addressId}", ADDRESS_ID)
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ADDRESS_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ADDRESS_ID.toString()))
                .andExpect(jsonPath("$.street").value("Av. Siempre Viva"));

        verify(addressService).update(eq(ACCOUNT_ID), eq(ADDRESS_ID), any(AddressDetails.class));
    }

    @Test
    void updateMapsInvalidAddressTo400() throws Exception {
        when(addressService.update(eq(ACCOUNT_ID), eq(ADDRESS_ID), any(AddressDetails.class)))
                .thenThrow(new InvalidAddressRequestException("El código postal debe tener entre 3 y 10 caracteres."));

        mockMvc.perform(put("/accounts/addresses/{addressId}", ADDRESS_ID)
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ADDRESS_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message")
                        .value("El código postal debe tener entre 3 y 10 caracteres."));
    }

    @Test
    void updateMapsMissingOrForeignAddressTo404() throws Exception {
        when(addressService.update(eq(ACCOUNT_ID), eq(ADDRESS_ID), any(AddressDetails.class)))
                .thenThrow(new AddressNotFoundException());

        mockMvc.perform(put("/accounts/addresses/{addressId}", ADDRESS_ID)
                        .with(csrf())
                        .with(authentication(accountAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ADDRESS_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ADDRESS_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La dirección no existe."));
    }

    @Test
    void updateRequiresSessionWithoutCallingService() throws Exception {
        mockMvc.perform(put("/accounts/addresses/{addressId}", ADDRESS_ID)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ADDRESS_BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(addressService);
    }

    @Test
    void deleteReturns204AndDelegates() throws Exception {
        mockMvc.perform(delete("/accounts/addresses/{addressId}", ADDRESS_ID)
                        .with(csrf())
                        .with(authentication(accountAuthentication())))
                .andExpect(status().isNoContent());

        verify(addressService).delete(ACCOUNT_ID, ADDRESS_ID);
    }

    @Test
    void deleteMapsMissingOrForeignAddressTo404() throws Exception {
        org.mockito.Mockito.doThrow(new AddressNotFoundException())
                .when(addressService).delete(ACCOUNT_ID, ADDRESS_ID);

        mockMvc.perform(delete("/accounts/addresses/{addressId}", ADDRESS_ID)
                        .with(csrf())
                        .with(authentication(accountAuthentication())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ADDRESS_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("La dirección no existe."));
    }

    @Test
    void deleteRequiresSessionWithoutCallingService() throws Exception {
        mockMvc.perform(delete("/accounts/addresses/{addressId}", ADDRESS_ID).with(csrf()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(addressService);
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
