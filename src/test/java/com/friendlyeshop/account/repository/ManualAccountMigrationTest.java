package com.friendlyeshop.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.HashSet;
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
class ManualAccountMigrationTest {
    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Test
    void appliesV1ToV8BackfillsExistingAccountsAndDropsDisplayName() throws Exception {
        migrate("7");
        assertThat(tables()).contains("sessions");
        UUID legacyId = insertLegacyAccount("  Legacy@Example.COM  ", "legacy-sub", "  Ada Lovelace  ");
        UUID legacyIdTwo = insertLegacyAccount("plain@example.com", "legacy-sub-2", "Grace");

        migrate(null);

        Map<String, Object> migrated = readAccount(legacyId);
        assertThat(migrated.get("email")).isEqualTo("legacy@example.com");
        assertThat(migrated.get("first_name")).isEqualTo("Ada Lovelace");
        assertThat(migrated.get("last_name")).isNull();
        assertThat(migrated.get("phone")).isNull();
        assertThat(migrated.get("email_verified")).isEqualTo(true);
        Map<String, Object> migratedTwo = readAccount(legacyIdTwo);
        assertThat(migratedTwo.get("email")).isEqualTo("plain@example.com");
        assertThat(migratedTwo.get("first_name")).isEqualTo("Grace");
        assertThat(migratedTwo.get("email_verified")).isEqualTo(true);

        Map<String, String> columns = accountColumns();
        assertThat(columns).doesNotContainKey("display_name");
        assertThat(columns).containsEntry("google_sub", "YES");
        assertThat(columns).containsEntry("first_name", "NO");
        assertThat(columns).containsEntry("email_verified", "NO");
        assertThat(columns).containsKeys("last_name", "phone");

        Set<String> tables = tables();
        assertThat(tables).contains(
                "account_tokens", "email_outbox", "spring_session", "spring_session_attributes");
        assertThat(tables).doesNotContain("sessions");
        Set<String> tokenIndexes = indexNames("account_tokens");
        assertThat(tokenIndexes).anyMatch(index -> index.contains("account_tokens_account_type_idx"));

        UUID manualId = UUID.randomUUID();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO accounts (id, email, first_name, last_name, phone, email_verified, "
                                + "role, created_at, updated_at) "
                                + "VALUES (?, 'manual@example.com', 'Manual', 'User', NULL, FALSE, "
                                + "'USER', NOW(), NOW())")) {
            statement.setObject(1, manualId);
            statement.executeUpdate();
        }
        Map<String, Object> manual = readAccount(manualId);
        assertThat(manual.get("google_sub")).isNull();
        assertThat(manual.get("email_verified")).isEqualTo(false);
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

    private UUID insertLegacyAccount(String email, String googleSub, String displayName) throws Exception {
        UUID id = UUID.randomUUID();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO accounts (id, email, google_sub, display_name) VALUES (?, ?, ?, ?)")) {
            statement.setObject(1, id);
            statement.setString(2, email);
            statement.setString(3, googleSub);
            statement.setString(4, displayName);
            statement.executeUpdate();
        }
        return id;
    }

    private Map<String, Object> readAccount(UUID id) throws Exception {
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT email, google_sub, first_name, last_name, phone, email_verified "
                                + "FROM accounts WHERE id = ?")) {
            statement.setObject(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                Map<String, Object> row = new HashMap<>();
                row.put("email", resultSet.getString("email"));
                row.put("google_sub", resultSet.getString("google_sub"));
                row.put("first_name", resultSet.getString("first_name"));
                row.put("last_name", resultSet.getString("last_name"));
                row.put("phone", resultSet.getString("phone"));
                row.put("email_verified", resultSet.getBoolean("email_verified"));
                return row;
            }
        }
    }

    private Map<String, String> accountColumns() throws Exception {
        Map<String, String> columns = new HashMap<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT column_name, is_nullable FROM information_schema.columns "
                                + "WHERE table_name = 'accounts'");
                ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                columns.put(resultSet.getString("column_name"), resultSet.getString("is_nullable"));
            }
        }
        return columns;
    }

    private Set<String> tables() throws Exception {
        Set<String> tables = new HashSet<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'");
                ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                tables.add(resultSet.getString("table_name"));
            }
        }
        return tables;
    }

    private Set<String> indexNames(String table) throws Exception {
        Set<String> indexes = new HashSet<>();
        try (Connection connection = connection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT indexname FROM pg_indexes WHERE tablename = ?")) {
            statement.setString(1, table);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    indexes.add(resultSet.getString("indexname"));
                }
            }
        }
        return indexes;
    }

    private Connection connection() throws Exception {
        return DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }
}
