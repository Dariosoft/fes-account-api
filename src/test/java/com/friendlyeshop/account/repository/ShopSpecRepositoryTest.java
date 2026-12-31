package com.friendlyeshop.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.ShopSpec;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopIdentityDetails;
import com.friendlyeshop.account.model.enums.ContactMethod;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class ShopSpecRepositoryTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private ShopSpecRepository shopSpecRepository;

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void savesAndFindsByShopIdKeepingNullableWhatsappPhone() {
        UUID shopId = seedShop("spec-one@example.com", "Ab12");
        ShopSpec saved = shopSpecRepository.saveAndFlush(
                ShopSpec.open(shopId, null, "spec-one@example.com", ContactMethod.EMAIL));

        ShopSpec found = shopSpecRepository.findByShopId(shopId).orElseThrow();
        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getShopId()).isEqualTo(shopId);
        assertThat(found.getWhatsappPhone()).isNull();
        assertThat(found.getContactEmail()).isEqualTo("spec-one@example.com");
        assertThat(found.getContactMethod()).isEqualTo(ContactMethod.EMAIL);
    }

    @Test
    void persistsWhatsappMethodAndPhone() {
        UUID shopId = seedShop("spec-two@example.com", "Cd34");
        shopSpecRepository.saveAndFlush(
                ShopSpec.open(shopId, "+5491123456789", "sales@example.com", ContactMethod.WHATSAPP));

        ShopSpec found = shopSpecRepository.findByShopId(shopId).orElseThrow();
        assertThat(found.getWhatsappPhone()).isEqualTo("+5491123456789");
        assertThat(found.getContactEmail()).isEqualTo("sales@example.com");
        assertThat(found.getContactMethod()).isEqualTo(ContactMethod.WHATSAPP);
    }

    @Test
    void rejectsASecondRowForTheSameShop() {
        UUID shopId = seedShop("spec-three@example.com", "Ef56");
        shopSpecRepository.saveAndFlush(
                ShopSpec.open(shopId, null, "owner@example.com", ContactMethod.EMAIL));

        assertThatThrownBy(() -> shopSpecRepository.saveAndFlush(
                        ShopSpec.open(shopId, null, "other@example.com", ContactMethod.EMAIL)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID seedShop(String email, String publicId) {
        Account account = accountRepository.saveAndFlush(
                Account.openGoogle(UUID.randomUUID().toString(), email, "Spec User", NOW));
        Shop shop = shopRepository.saveAndFlush(Shop.open(
                account.getId(),
                new ShopDetails("Tienda", null),
                ShopIdentityDetails.from("tienda-" + publicId.toLowerCase(), publicId),
                NOW));
        return shop.getId();
    }
}
