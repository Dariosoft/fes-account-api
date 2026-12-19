package com.friendlyeshop.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class ShopMigrationTest {
    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Test
    void backfillsUniquePublicIdAndNormalizedSlugFromV5ToV6() throws Exception {
        migrate("5");
        insertExistingShops();
        migrate(null);

        List<MigratedShop> shops = readMigratedShops();
        assertThat(shops).hasSize(6);
        assertUniqueBase62PublicIds(shops);
        assertExpectedSlugs(shops);
        assertColumnsAreNotNull();
        assertPublicIdIndexExistsWithoutUniqueSlugIndex();
    }

    private void migrate(String target) {
        var configuration = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration");
        if (target != null) {
            configuration.target(MigrationVersion.fromVersion(target));
        }
        configuration.load().migrate();
    }

    private void insertExistingShops() throws Exception {
        try (Connection connection = connection()) {
            insertShop(connection, insertAccount(connection, "mig-1", "mig1@example.com"), "Café & Pan");
            insertShop(connection, insertAccount(connection, "mig-2", "mig2@example.com"), "Café & Pan");
            insertShop(connection, insertAccount(connection, "mig-3", "mig3@example.com"), "Admin");
            insertShop(connection, insertAccount(connection, "mig-4", "mig4@example.com"), "!!! ###");
            insertShop(connection, insertAccount(connection, "mig-5", "mig5@example.com"), "Ñandú & Té");
            insertShop(connection, insertAccount(connection, "mig-6", "mig6@example.com"), "Tienda de Ada");
        }
    }

    private UUID insertAccount(Connection connection, String googleSub, String email) throws Exception {
        UUID accountId = UUID.randomUUID();
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO accounts (id, email, google_sub, display_name) VALUES (?, ?, ?, 'Seller')")) {
            statement.setObject(1, accountId);
            statement.setString(2, email);
            statement.setString(3, googleSub);
            statement.executeUpdate();
        }
        return accountId;
    }

    private void insertShop(Connection connection, UUID accountId, String name) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO shops (id, account_id, name, created_at, updated_at) "
                        + "VALUES (?, ?, ?, NOW(), NOW())")) {
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, accountId);
            statement.setString(3, name);
            statement.executeUpdate();
        }
    }

    private List<MigratedShop> readMigratedShops() throws Exception {
        List<MigratedShop> shops = new ArrayList<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT name, public_id, slug FROM shops");
                ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                shops.add(new MigratedShop(resultSet.getString("name"),
                        resultSet.getString("public_id"), resultSet.getString("slug")));
            }
        }
        return shops;
    }

    private void assertUniqueBase62PublicIds(List<MigratedShop> shops) {
        Set<String> publicIds = new HashSet<>();
        for (MigratedShop shop : shops) {
            assertThat(shop.publicId()).matches("^[A-Za-z0-9]{4}$");
            publicIds.add(shop.publicId());
        }
        assertThat(publicIds).hasSize(shops.size());
    }

    private void assertExpectedSlugs(List<MigratedShop> shops) {
        Map<String, List<String>> slugsByName = new HashMap<>();
        for (MigratedShop shop : shops) {
            slugsByName.computeIfAbsent(shop.name(), key -> new ArrayList<>()).add(shop.slug());
        }
        assertThat(slugsByName.get("Café & Pan")).containsExactly("cafe-pan", "cafe-pan");
        assertThat(slugsByName.get("Ñandú & Té")).containsExactly("nandu-te");
        assertThat(slugsByName.get("Tienda de Ada")).containsExactly("tienda-de-ada");
        for (MigratedShop shop : shops) {
            if (shop.name().equals("Admin") || shop.name().equals("!!! ###")) {
                assertThat(shop.slug()).isEqualTo("shop-" + shop.publicId().toLowerCase());
            }
        }
    }

    private void assertColumnsAreNotNull() throws Exception {
        Map<String, String> nullability = new HashMap<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT column_name, is_nullable FROM information_schema.columns "
                                + "WHERE table_name = 'shops' AND column_name IN ('public_id', 'slug')");
                ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                nullability.put(resultSet.getString("column_name"), resultSet.getString("is_nullable"));
            }
        }
        assertThat(nullability).containsEntry("public_id", "NO").containsEntry("slug", "NO");
    }

    private void assertPublicIdIndexExistsWithoutUniqueSlugIndex() throws Exception {
        List<String> indexDefinitions = new ArrayList<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT indexdef FROM pg_indexes WHERE tablename = 'shops'");
                ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                indexDefinitions.add(resultSet.getString("indexdef").toLowerCase());
            }
        }
        assertThat(indexDefinitions).anyMatch(definition ->
                definition.contains("unique") && definition.contains("shops_public_id_uidx"));
        assertThat(indexDefinitions).noneMatch(definition ->
                definition.contains("unique") && definition.contains("(slug)"));
    }

    private Connection connection() throws Exception {
        return DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    private record MigratedShop(String name, String publicId, String slug) {
    }
}
