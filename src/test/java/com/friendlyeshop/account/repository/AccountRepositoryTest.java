package com.friendlyeshop.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.model.Account;
import java.time.Instant;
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
class AccountRepositoryTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void findsByEmailAndGoogleSubjectAndUpdatesWithoutDuplicating() {
        Instant now = Instant.parse("2026-09-26T12:00:00Z");
        Account created = Account.openGoogle("google-sub-1", "ada@example.com", "Ada", now);

        accountRepository.save(created);

        Account found = accountRepository.findByGoogleSub("google-sub-1").orElseThrow();
        assertThat(found.getId()).isEqualTo(created.getId());
        assertThat(found.getEmail()).isEqualTo("ada@example.com");
        assertThat(found.getFirstName()).isEqualTo("Ada");
        assertThat(accountRepository.findByEmail("ada@example.com")).contains(found);
        assertThat(accountRepository.existsByEmail("ada@example.com")).isTrue();
        assertThat(accountRepository.existsByEmail("missing@example.com")).isFalse();

        found.changePassword("new-hash", now.plusSeconds(30));
        accountRepository.save(found);

        assertThat(accountRepository.count()).isEqualTo(1);
        Account updated = accountRepository.findByEmail("ada@example.com").orElseThrow();
        assertThat(updated.getId()).isEqualTo(created.getId());
        assertThat(updated.getPasswordHash()).isEqualTo("new-hash");
    }

    @Test
    void allowsMultipleManualAccountsWithNullGoogleSubject() {
        Instant now = Instant.parse("2026-09-26T12:00:00Z");
        Account first = Account.openManual("one@example.com", "hash-1", "One", "User", null, now);
        Account second = Account.openManual("two@example.com", "hash-2", "Two", "User", null, now);

        accountRepository.saveAndFlush(first);
        accountRepository.saveAndFlush(second);

        assertThat(accountRepository.findByEmail("one@example.com").orElseThrow().getGoogleSub()).isNull();
        assertThat(accountRepository.findByEmail("two@example.com").orElseThrow().getGoogleSub()).isNull();
    }

    @Test
    void rejectsDuplicateNonBlankGoogleSubject() {
        Instant now = Instant.parse("2026-09-26T12:00:00Z");
        accountRepository.saveAndFlush(Account.openGoogle("same-sub", "one@example.com", "One", now));

        Account duplicate = Account.openGoogle("same-sub", "two@example.com", "Two", now);

        assertThatThrownBy(() -> accountRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
