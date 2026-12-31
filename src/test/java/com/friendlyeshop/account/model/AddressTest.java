package com.friendlyeshop.account.model;

import static org.assertj.core.api.Assertions.assertThat;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AddressTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    void openCreatesAddressOwnedByAccountWithTimestamps() {
        Address address = Address.open(ACCOUNT_ID, details("Casa"), NOW);

        assertThat(address.getId()).isNotNull();
        assertThat(address.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(address.getLabel()).isEqualTo("Casa");
        assertThat(address.getStreet()).isEqualTo("Av. Siempre Viva");
        assertThat(address.getNumber()).isEqualTo("742");
        assertThat(address.getLocality()).isEqualTo("Springfield");
        assertThat(address.getPostalCode()).isEqualTo("1234");
        assertThat(address.getProvince()).isEqualTo("Buenos Aires");
        assertThat(address.getCreatedAt()).isEqualTo(NOW);
        assertThat(address.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void replaceUpdatesEveryFieldAndKeepsIdOwnerAndCreationTime() {
        Address address = Address.open(ACCOUNT_ID, details("Casa"), NOW);
        UUID id = address.getId();

        address.replace(
                new AddressDetails(null, "Otra calle", "99", "Rosario", "2000", "Santa Fe"),
                NOW.plusSeconds(120));

        assertThat(address.getId()).isEqualTo(id);
        assertThat(address.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(address.getCreatedAt()).isEqualTo(NOW);
        assertThat(address.getUpdatedAt()).isEqualTo(NOW.plusSeconds(120));
        assertThat(address.getLabel()).isNull();
        assertThat(address.getStreet()).isEqualTo("Otra calle");
        assertThat(address.getNumber()).isEqualTo("99");
        assertThat(address.getLocality()).isEqualTo("Rosario");
        assertThat(address.getPostalCode()).isEqualTo("2000");
        assertThat(address.getProvince()).isEqualTo("Santa Fe");
    }

    private static AddressDetails details(String label) {
        return new AddressDetails(
                label, "Av. Siempre Viva", "742", "Springfield", "1234", "Buenos Aires");
    }
}
