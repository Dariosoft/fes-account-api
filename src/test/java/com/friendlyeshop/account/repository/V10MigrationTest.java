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
class V10MigrationTest {
    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Test
    void migratesFromV9CreatingAddressesAndSeedingShopSpecsAndDroppingPhone() throws Exception {
        migrate("9");
        UUID ownerId = insertAccount("owner@example.com", "Owner", "User", "+54 11 5555");
        UUID otherId = insertAccount("other@example.com", "Other", "User", null);
        UUID shopOne = insertShop(ownerId, "Tienda uno", "tienda-uno", "Ab12");
        UUID shopTwo = insertShop(otherId, "Tienda dos", "tienda-dos", "Cd34");
        insertSpringSession();

        migrate(null);

        Set<String> accountsColumns = columns("accounts");
        assertThat(accountsColumns).doesNotContain("phone");
        assertThat(accountsColumns).contains("email", "first_name", "last_name", "email_verified");

        Set<String> shopSpecsColumns = columns("shop_specs");
        assertThat(shopSpecsColumns).containsExactlyInAnyOrder(
                "id", "shop_id", "whatsapp_phone", "contact_email", "contact_method");
        Set<String> addressesColumns = columns("addresses");
        assertThat(addressesColumns).contains(
                "id", "account_id", "label", "street", "number", "locality", "postal_code",
                "province", "created_at", "updated_at");

        Map<UUID, ShopSpecRow> specs = shopSpecsByShop();
        assertThat(specs).hasSize(2);
        assertThat(specs.get(shopOne).contactEmail()).isEqualTo("owner@example.com");
        assertThat(specs.get(shopOne).contactMethod()).isEqualTo("email");
        assertThat(specs.get(shopOne).whatsappPhone()).isNull();
        assertThat(specs.get(shopOne).id()).isNotNull();
        assertThat(specs.get(shopTwo).contactEmail()).isEqualTo("other@example.com");
        assertThat(specs.get(shopTwo).contactMethod()).isEqualTo("email");
        assertThat(specs.get(shopTwo).whatsappPhone()).isNull();

        assertThat(readString("SELECT email FROM accounts WHERE id = ?", ownerId)).isEqualTo("owner@example.com");
        assertThat(readString("SELECT first_name FROM accounts WHERE id = ?", ownerId)).isEqualTo("Owner");
        assertThat(readString("SELECT last_name FROM accounts WHERE id = ?", ownerId)).isEqualTo("User");
        assertThat(readString("SELECT name FROM shops WHERE id = ?", shopOne)).isEqualTo("Tienda uno");
        assertThat(readString("SELECT slug FROM shops WHERE id = ?", shopOne)).isEqualTo("tienda-uno");
        assertThat(readString("SELECT public_id FROM shops WHERE id = ?", shopOne)).isEqualTo("Ab12");
        assertThat(count("SPRING_SESSION")).isEqualTo(1);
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

    private UUID insertAccount(String email, String firstName, String lastName, String phone) throws Exception {
        UUID id = UUID.randomUUID();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO accounts (id, email, first_name, last_name, phone, email_verified, "
                                + "role, created_at, updated_at) "
                                + "VALUES (?, ?, ?, ?, ?, TRUE, 'USER', NOW(), NOW())")) {
            statement.setObject(1, id);
            statement.setString(2, email);
            statement.setString(3, firstName);
            statement.setString(4, lastName);
            statement.setString(5, phone);
            statement.executeUpdate();
        }
        return id;
    }

    private UUID insertShop(UUID accountId, String name, String slug, String publicId) throws Exception {
        UUID id = UUID.randomUUID();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO shops (id, account_id, public_id, slug, name, description, "
                                + "created_at, updated_at) VALUES (?, ?, ?, ?, ?, NULL, NOW(), NOW())")) {
            statement.setObject(1, id);
            statement.setObject(2, accountId);
            statement.setString(3, publicId);
            statement.setString(4, slug);
            statement.setString(5, name);
            statement.executeUpdate();
        }
        return id;
    }

    private void insertSpringSession() throws Exception {
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO spring_session (PRIMARY_ID, SESSION_ID, CREATION_TIME, "
                                + "LAST_ACCESS_TIME, MAX_INACTIVE_INTERVAL, EXPIRY_TIME, PRINCIPAL_NAME) "
                                + "VALUES ('11111111-1111-1111-1111-111111111111', "
                                + "'11111111-1111-1111-1111-111111111111', 1, 1, 60, 2, 'owner@example.com')")) {
            statement.executeUpdate();
        }
    }

    private Map<UUID, ShopSpecRow> shopSpecsByShop() throws Exception {
        Map<UUID, ShopSpecRow> rows = new HashMap<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT id, shop_id, whatsapp_phone, contact_email, contact_method FROM shop_specs");
                ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                UUID shopId = resultSet.getObject("shop_id", UUID.class);
                rows.put(shopId, new ShopSpecRow(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getString("whatsapp_phone"),
                        resultSet.getString("contact_email"),
                        resultSet.getString("contact_method")));
            }
        }
        return rows;
    }

    private Set<String> columns(String table) throws Exception {
        Set<String> columns = new HashSet<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT column_name FROM information_schema.columns WHERE table_name = ?")) {
            statement.setString(1, table);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    columns.add(resultSet.getString("column_name"));
                }
            }
        }
        return columns;
    }

    private String readString(String sql, UUID id) throws Exception {
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                return resultSet.getString(1);
            }
        }
    }

    private long count(String table) throws Exception {
        List<Long> counts = new ArrayList<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM " + table);
                ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            counts.add(resultSet.getLong(1));
        }
        return counts.get(0);
    }

    private Connection connection() throws Exception {
        return DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    private record ShopSpecRow(UUID id, String whatsappPhone, String contactEmail, String contactMethod) {
    }
}
