package com.friendlyeshop.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.ShopTheme;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopThemeDetails;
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
class ShopRepositoryTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void savesAndFindsShopByAccountId() {
        UUID accountId = seedAccount("shop-sub-1", "shop1@example.com");

        Shop saved = shopRepository.saveAndFlush(
                Shop.open(accountId, new ShopDetails("Tienda", "Descripción"), NOW));

        Shop found = shopRepository.findByAccountId(accountId).orElseThrow();
        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getAccountId()).isEqualTo(accountId);
        assertThat(found.getName()).isEqualTo("Tienda");
        assertThat(found.getDescription()).isEqualTo("Descripción");
    }

    @Test
    void rejectsASecondShopForTheSameAccount() {
        UUID accountId = seedAccount("shop-sub-2", "shop2@example.com");
        shopRepository.saveAndFlush(Shop.open(accountId, new ShopDetails("Tienda", null), NOW));

        assertThatThrownBy(() -> shopRepository.saveAndFlush(
                        Shop.open(accountId, new ShopDetails("Otra", null), NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void allowsTwoAccountsToShareTheSameShopName() {
        UUID firstAccount = seedAccount("shop-sub-3", "shop3@example.com");
        UUID secondAccount = seedAccount("shop-sub-4", "shop4@example.com");

        shopRepository.saveAndFlush(Shop.open(firstAccount, new ShopDetails("Misma tienda", null), NOW));
        shopRepository.saveAndFlush(Shop.open(secondAccount, new ShopDetails("Misma tienda", null), NOW));

        assertThat(shopRepository.findByAccountId(firstAccount)).isPresent();
        assertThat(shopRepository.findByAccountId(secondAccount)).isPresent();
    }

    @Test
    void persistsThemeInItsOwnTableAndLogoInShop() {
        UUID accountId = seedAccount("shop-sub-5", "shop5@example.com");
        ShopThemeDetails theme = new ShopThemeDetails(
                "#111111", "#222222", "#333333", "#444444", "#555555");
        Shop shop = Shop.open(accountId, new ShopDetails("Tienda", "Descripción", theme, null, false), NOW);
        shop.assignLogo("shops/" + shop.getId() + "/logo");

        shopRepository.saveAndFlush(shop);

        Shop found = shopRepository.findByAccountId(accountId).orElseThrow();
        assertThat(found.getTheme().getHeaderBackground()).isEqualTo("#111111");
        assertThat(found.getTheme().getHeaderBorder()).isEqualTo("#222222");
        assertThat(found.getTheme().getPrimaryColor()).isEqualTo("#333333");
        assertThat(found.getTheme().getAccentColor()).isEqualTo("#444444");
        assertThat(found.getTheme().getComponentBorder()).isEqualTo("#555555");
        assertThat(found.getLogoObjectKey()).isEqualTo("shops/" + shop.getId() + "/logo");
    }

    @Test
    void newShopsGetTheDefaultTheme() {
        UUID accountId = seedAccount("shop-sub-6", "shop6@example.com");

        shopRepository.saveAndFlush(Shop.open(accountId, new ShopDetails("Tienda", null), NOW));

        Shop found = shopRepository.findByAccountId(accountId).orElseThrow();
        assertThat(found.getTheme().getHeaderBackground()).isEqualTo(ShopTheme.DEFAULT_HEADER_BACKGROUND);
        assertThat(found.getTheme().getPrimaryColor()).isEqualTo(ShopTheme.DEFAULT_PRIMARY);
        assertThat(found.getLogoObjectKey()).isNull();
    }

    private UUID seedAccount(String googleSub, String email) {
        Account account = accountRepository.saveAndFlush(Account.open(googleSub, email, "Tienda User", NOW));
        return account.getId();
    }
}
