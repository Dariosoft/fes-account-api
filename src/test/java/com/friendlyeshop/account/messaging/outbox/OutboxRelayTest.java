package com.friendlyeshop.account.messaging.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailMessage;
import com.friendlyeshop.account.messaging.rabbit.publisher.AccountEmailPublisher;
import com.friendlyeshop.account.model.EmailOutbox;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.EmailOutboxRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Mock
    private EmailOutboxRepository emailOutboxRepository;

    @Mock
    private AccountEmailPublisher accountEmailPublisher;

    @Test
    void publishesDueOutboxClearsActionUrlAndMarksPublished() {
        EmailOutbox outbox = pendingOutbox();
        when(emailOutboxRepository.findDue(NOW, PageRequest.of(0, 50))).thenReturn(List.of(outbox));
        OutboxRelay relay = new OutboxRelay(emailOutboxRepository, accountEmailPublisher);

        relay.publishPending(NOW);

        ArgumentCaptor<AccountEmailMessage> published = ArgumentCaptor.forClass(AccountEmailMessage.class);
        verify(accountEmailPublisher).publish(published.capture());
        AccountEmailMessage message = published.getValue();
        assertThat(message.messageId()).isEqualTo(outbox.getMessageId());
        assertThat(message.template()).isEqualTo(EmailTemplate.ACCOUNT_VERIFICATION);
        assertThat(message.to()).isEqualTo("ada@example.com");
        assertThat(message.variables().actionUrl())
                .isEqualTo("http://store.example.test/auth/verify-email?token=raw");
        assertThat(message.variables().expiresInMinutes()).isEqualTo(15);
        assertThat(message.variables().recipientName()).isEqualTo("Ada Lovelace");
        assertThat(outbox.getPublishedAt()).isEqualTo(NOW);
        assertThat(outbox.getActionUrl()).isNull();
        assertThat(outbox.getAttempts()).isZero();
        verify(emailOutboxRepository).save(outbox);
        verify(emailOutboxRepository, never()).delete(any());
    }

    @Test
    void failedPublishKeepsRowPendingWithBackoffAndError() {
        EmailOutbox outbox = pendingOutbox();
        when(emailOutboxRepository.findDue(NOW, PageRequest.of(0, 50))).thenReturn(List.of(outbox));
        doThrow(new AmqpException("rabbit down")).when(accountEmailPublisher).publish(any());
        OutboxRelay relay = new OutboxRelay(emailOutboxRepository, accountEmailPublisher);

        relay.publishPending(NOW);

        assertThat(outbox.getPublishedAt()).isNull();
        assertThat(outbox.getActionUrl()).isEqualTo("http://store.example.test/auth/verify-email?token=raw");
        assertThat(outbox.getAttempts()).isEqualTo(1);
        assertThat(outbox.getLastError()).isEqualTo("rabbit down");
        assertThat(outbox.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(5));
        verify(emailOutboxRepository).save(outbox);
        verify(emailOutboxRepository, never()).delete(any());
    }

    private static EmailOutbox pendingOutbox() {
        return EmailOutbox.pending(
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                EmailTemplate.ACCOUNT_VERIFICATION,
                "ada@example.com",
                "http://store.example.test/auth/verify-email?token=raw",
                15,
                "Ada Lovelace",
                "account.email",
                NOW);
    }
}
