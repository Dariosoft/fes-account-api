package com.friendlyeshop.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Address;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class AddressRepositoryTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void listsOwnAddressesOrderedByCreationDescending() {
        UUID accountId = seedAccount("address-order@example.com");

        addressRepository.saveAndFlush(Address.open(accountId, details("Primera"), NOW));
        addressRepository.saveAndFlush(Address.open(accountId, details("Tercera"), NOW.plusSeconds(120)));
        addressRepository.saveAndFlush(Address.open(accountId, details("Segunda"), NOW.plusSeconds(60)));

        List<Address> addresses = addressRepository.findByAccountIdOrderByCreatedAtDesc(accountId);

        assertThat(addresses).extracting(Address::getLabel)
                .containsExactly("Tercera", "Segunda", "Primera");
    }

    @Test
    void findsOnlyAddressesMatchingIdAndOwner() {
        UUID ownerId = seedAccount("address-owner@example.com");
        UUID otherId = seedAccount("address-other@example.com");
        Address saved = addressRepository.saveAndFlush(Address.open(ownerId, details("Casa"), NOW));

        assertThat(addressRepository.findByIdAndAccountId(saved.getId(), ownerId))
                .map(Address::getId).contains(saved.getId());
        assertThat(addressRepository.findByIdAndAccountId(saved.getId(), otherId)).isEmpty();
        assertThat(addressRepository.findByIdAndAccountId(UUID.randomUUID(), ownerId)).isEmpty();
    }

    @Test
    void listsEmptyForAnotherAccountAndKeepsNullableLabel() {
        UUID ownerId = seedAccount("address-label@example.com");
        UUID otherId = seedAccount("address-empty@example.com");
        Address saved = addressRepository.saveAndFlush(Address.open(
                ownerId, new AddressDetails(null, "Calle", "1", "Localidad", "123", "Provincia"), NOW));

        assertThat(saved.getLabel()).isNull();
        assertThat(addressRepository.findByAccountIdOrderByCreatedAtDesc(otherId)).isEmpty();
        assertThat(addressRepository.findByAccountIdOrderByCreatedAtDesc(ownerId))
                .singleElement()
                .satisfies(address -> assertThat(address.getLabel()).isNull());
    }

    private UUID seedAccount(String email) {
        Account account = accountRepository.saveAndFlush(
                Account.openGoogle(UUID.randomUUID().toString(), email, "Address User", NOW));
        return account.getId();
    }

    private static AddressDetails details(String label) {
        return new AddressDetails(
                label, "Av. Siempre Viva", "742", "Springfield", "1234", "Buenos Aires");
    }
}
