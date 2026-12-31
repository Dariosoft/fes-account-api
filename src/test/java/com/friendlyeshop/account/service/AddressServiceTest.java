package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.exception.AddressNotFoundException;
import com.friendlyeshop.account.exception.InvalidAddressRequestException;
import com.friendlyeshop.account.model.Address;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import com.friendlyeshop.account.model.dto.out.AddressResponse;
import com.friendlyeshop.account.repository.AddressRepository;
import com.friendlyeshop.account.validation.AddressDataValidator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AddressServiceTest {
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final UUID OTHER_ACCOUNT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final UUID ADDRESS_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Mock
    private AddressRepository addressRepository;

    private AddressService addressService;

    @BeforeEach
    void setUp() {
        addressService = new AddressService(addressRepository, new AddressDataValidator());
    }

    @Test
    void listsOnlyOwnAddressesInRepositoryOrderWithoutLimit() {
        List<Address> addresses = new ArrayList<>();
        for (int index = 54; index >= 0; index--) {
            addresses.add(Address.open(ACCOUNT_ID, details("Dirección " + index), NOW.plusSeconds(index)));
        }
        when(addressRepository.findByAccountIdOrderByCreatedAtDesc(ACCOUNT_ID)).thenReturn(addresses);

        List<AddressResponse> responses = addressService.listOwn(ACCOUNT_ID);

        assertThat(responses).hasSize(55);
        assertThat(responses.get(0).label()).isEqualTo("Dirección 54");
        assertThat(responses.get(54).label()).isEqualTo("Dirección 0");
        verify(addressRepository).findByAccountIdOrderByCreatedAtDesc(ACCOUNT_ID);
    }

    @Test
    void listsEmptyWhenAccountHasNoAddresses() {
        when(addressRepository.findByAccountIdOrderByCreatedAtDesc(ACCOUNT_ID)).thenReturn(List.of());

        assertThat(addressService.listOwn(ACCOUNT_ID)).isEmpty();
    }

    @Test
    void createsAddressWithTrimmedFieldsAndNullBlankLabel() {
        when(addressRepository.save(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AddressResponse response = addressService.create(ACCOUNT_ID, details("   "));

        ArgumentCaptor<Address> captor = ArgumentCaptor.forClass(Address.class);
        verify(addressRepository).save(captor.capture());
        Address saved = captor.getValue();
        assertThat(saved.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(saved.getLabel()).isNull();
        assertThat(saved.getStreet()).isEqualTo("Av. Siempre Viva");
        assertThat(saved.getNumber()).isEqualTo("742");
        assertThat(saved.getLocality()).isEqualTo("Springfield");
        assertThat(saved.getPostalCode()).isEqualTo("1234");
        assertThat(saved.getProvince()).isEqualTo("Buenos Aires");
        assertThat(response.id()).isEqualTo(saved.getId());
        assertThat(response.label()).isNull();
    }

    @Test
    void createsAddressTrimmingOuterSpaces() {
        when(addressRepository.save(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AddressResponse response = addressService.create(ACCOUNT_ID, new AddressDetails(
                "  Casa  ", "  Calle  ", "  1  ", "  Localidad  ", "  123  ", "  Provincia  "));

        assertThat(response.label()).isEqualTo("Casa");
        assertThat(response.street()).isEqualTo("Calle");
        assertThat(response.number()).isEqualTo("1");
        assertThat(response.locality()).isEqualTo("Localidad");
        assertThat(response.postalCode()).isEqualTo("123");
        assertThat(response.province()).isEqualTo("Provincia");
    }

    @Test
    void rejectsInvalidAddressOnCreateWithoutSaving() {
        assertThatThrownBy(() -> addressService.create(ACCOUNT_ID, new AddressDetails(
                "Casa", " ", "1", "Localidad", "123", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage("La calle es obligatoria.");

        verify(addressRepository, never()).save(any(Address.class));
    }

    @Test
    void updatesOwnAddressAsFullReplacementAndClearsOmittedLabel() {
        Address existing = Address.open(ACCOUNT_ID, details("Casa"), NOW);
        UUID existingId = existing.getId();
        when(addressRepository.findByIdAndAccountId(ADDRESS_ID, ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(addressRepository.save(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AddressResponse response = addressService.update(ACCOUNT_ID, ADDRESS_ID, new AddressDetails(
                null, "  Nueva calle  ", " 99 ", " Rosario ", " 2000 ", " Santa Fe "));

        assertThat(existing.getId()).isEqualTo(existingId);
        assertThat(existing.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(existing.getLabel()).isNull();
        assertThat(existing.getStreet()).isEqualTo("Nueva calle");
        assertThat(existing.getNumber()).isEqualTo("99");
        assertThat(existing.getLocality()).isEqualTo("Rosario");
        assertThat(existing.getPostalCode()).isEqualTo("2000");
        assertThat(existing.getProvince()).isEqualTo("Santa Fe");
        assertThat(existing.getCreatedAt()).isEqualTo(NOW);
        assertThat(existing.getUpdatedAt()).isAfterOrEqualTo(NOW);
        assertThat(response.label()).isNull();
        assertThat(response.street()).isEqualTo("Nueva calle");
        verify(addressRepository).save(existing);
    }

    @Test
    void rejectsInvalidUpdateWithoutModifyingAddress() {
        Address existing = Address.open(ACCOUNT_ID, details("Casa"), NOW);
        when(addressRepository.findByIdAndAccountId(ADDRESS_ID, ACCOUNT_ID)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> addressService.update(ACCOUNT_ID, ADDRESS_ID, new AddressDetails(
                "Otra", "Calle", "1", "Localidad", "12", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage("El código postal debe tener entre 3 y 10 caracteres.");

        assertThat(existing.getLabel()).isEqualTo("Casa");
        assertThat(existing.getStreet()).isEqualTo("Av. Siempre Viva");
        verify(addressRepository, never()).save(any(Address.class));
    }

    @Test
    void reportsNotFoundWhenUpdatingMissingOrForeignAddressWithoutSaving() {
        when(addressRepository.findByIdAndAccountId(ADDRESS_ID, ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> addressService.update(ACCOUNT_ID, ADDRESS_ID, details("Casa")))
                .isInstanceOfSatisfying(AddressNotFoundException.class, exception -> {
                    assertThat(exception.getMessage()).isEqualTo("La dirección no existe.");
                });

        verify(addressRepository, never()).save(any(Address.class));
    }

    @Test
    void deletesOwnAddress() {
        Address existing = Address.open(ACCOUNT_ID, details("Casa"), NOW);
        when(addressRepository.findByIdAndAccountId(ADDRESS_ID, ACCOUNT_ID)).thenReturn(Optional.of(existing));

        addressService.delete(ACCOUNT_ID, ADDRESS_ID);

        verify(addressRepository).delete(existing);
    }

    @Test
    void reportsNotFoundWhenDeletingMissingOrForeignAddress() {
        when(addressRepository.findByIdAndAccountId(ADDRESS_ID, OTHER_ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> addressService.delete(OTHER_ACCOUNT_ID, ADDRESS_ID))
                .isInstanceOf(AddressNotFoundException.class);

        verify(addressRepository, never()).delete(any(Address.class));
    }

    private static AddressDetails details(String label) {
        return new AddressDetails(
                label, "Av. Siempre Viva", "742", "Springfield", "1234", "Buenos Aires");
    }
}
