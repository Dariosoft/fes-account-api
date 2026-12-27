package com.friendlyeshop.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.model.EmailOutbox;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class EmailOutboxRepositoryTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private EmailOutboxRepository emailOutboxRepository;

    @Test
    void rejectsDuplicateMessageId() {
        UUID messageId = UUID.randomUUID();
        emailOutboxRepository.saveAndFlush(outbox(messageId, NOW, "http://store.example.test/one"));

        EmailOutbox duplicate = outbox(messageId, NOW, "http://store.example.test/two");

        assertThatThrownBy(() -> emailOutboxRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findsDuePendingMessagesOrderedByCreationAndHonorsLimit() {
        EmailOutbox later = outbox(UUID.randomUUID(), NOW.plusSeconds(20), "http://store.example.test/later");
        EmailOutbox earlier = outbox(UUID.randomUUID(), NOW, "http://store.example.test/earlier");
        EmailOutbox future = outbox(UUID.randomUUID(), NOW.plusSeconds(600), "http://store.example.test/future");
        EmailOutbox published = outbox(UUID.randomUUID(), NOW, "http://store.example.test/published");
        published.markPublished(NOW);
        emailOutboxRepository.saveAllAndFlush(List.of(later, earlier, future, published));

        var due = emailOutboxRepository.findDue(NOW.plusSeconds(30), PageRequest.of(0, 10));

        assertThat(due).extracting(EmailOutbox::getId).containsExactly(earlier.getId(), later.getId());
        var limited = emailOutboxRepository.findDue(NOW.plusSeconds(30), PageRequest.of(0, 1));
        assertThat(limited).extracting(EmailOutbox::getId).containsExactly(earlier.getId());
    }

    @Test
    void persistsRetryStateAndPublishingClearsActionUrl() {
        EmailOutbox outbox = outbox(UUID.randomUUID(), NOW, "http://store.example.test/action");
        emailOutboxRepository.saveAndFlush(outbox);

        outbox.registerFailure("rabbit down", NOW.plusSeconds(5));
        emailOutboxRepository.saveAndFlush(outbox);

        EmailOutbox retried = emailOutboxRepository.findById(outbox.getId()).orElseThrow();
        assertThat(retried.getAttempts()).isEqualTo(1);
        assertThat(retried.getLastError()).isEqualTo("rabbit down");
        assertThat(retried.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(5));
        assertThat(retried.getPublishedAt()).isNull();

        retried.markPublished(NOW.plusSeconds(10));
        emailOutboxRepository.saveAndFlush(retried);

        EmailOutbox published = emailOutboxRepository.findById(outbox.getId()).orElseThrow();
        assertThat(published.getPublishedAt()).isEqualTo(NOW.plusSeconds(10));
        assertThat(published.getActionUrl()).isNull();
        assertThat(emailOutboxRepository.findDue(NOW.plusSeconds(30), PageRequest.of(0, 10))).isEmpty();
    }

    private static EmailOutbox outbox(UUID messageId, Instant now, String actionUrl) {
        return EmailOutbox.pending(
                messageId,
                EmailTemplate.ACCOUNT_VERIFICATION,
                "ada@example.com",
                actionUrl,
                15,
                "Ada Lovelace",
                "account.email",
                now);
    }
}
