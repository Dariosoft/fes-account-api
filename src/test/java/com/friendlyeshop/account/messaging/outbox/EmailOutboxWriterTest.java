package com.friendlyeshop.account.messaging.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.model.EmailOutbox;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.EmailOutboxRepository;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

@ExtendWith(MockitoExtension.class)
class EmailOutboxWriterTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Mock
    private EmailOutboxRepository emailOutboxRepository;

    @Test
    void persistsMessageWithRoutingKeyNextAttemptAndUniqueMessageId() {
        EmailOutboxWriter writer = new EmailOutboxWriter(emailOutboxRepository);
        AccountEmailVariables variables = new AccountEmailVariables(
                "http://store.example.test/auth/verify-email?token=abc", 15, "Ada Lovelace");

        writer.enqueue(EmailTemplate.ACCOUNT_VERIFICATION, "ada@example.com", variables, NOW);
        writer.enqueue(EmailTemplate.ACCOUNT_VERIFICATION, "ada@example.com", variables, NOW);

        ArgumentCaptor<EmailOutbox> saved = ArgumentCaptor.forClass(EmailOutbox.class);
        verify(emailOutboxRepository, times(2)).saveAndFlush(saved.capture());
        EmailOutbox first = saved.getAllValues().get(0);
        EmailOutbox second = saved.getAllValues().get(1);
        assertThat(first.getMessageId()).isNotNull().isNotEqualTo(second.getMessageId());
        assertThat(first.getTemplate()).isEqualTo(EmailTemplate.ACCOUNT_VERIFICATION);
        assertThat(first.getToEmail()).isEqualTo("ada@example.com");
        assertThat(first.getActionUrl()).isEqualTo("http://store.example.test/auth/verify-email?token=abc");
        assertThat(first.getExpiresInMinutes()).isEqualTo(15);
        assertThat(first.getRecipientName()).isEqualTo("Ada Lovelace");
        assertThat(first.getRoutingKey()).isEqualTo("account.email");
        assertThat(first.getCreatedAt()).isEqualTo(NOW);
        assertThat(first.getNextAttemptAt()).isEqualTo(NOW);
        assertThat(first.getAttempts()).isZero();
        assertThat(first.getPublishedAt()).isNull();
    }

    @Test
    void translatesPersistenceFailureToOutboxUnavailableException() {
        EmailOutboxWriter writer = new EmailOutboxWriter(emailOutboxRepository);
        AccountEmailVariables variables = new AccountEmailVariables(
                "http://store.example.test/auth/reset-password?token=abc", 15, "Ada Lovelace");
        when(emailOutboxRepository.saveAndFlush(any()))
                .thenThrow(new DataAccessResourceFailureException("database down"));

        assertThatThrownBy(() -> writer.enqueue(
                EmailTemplate.PASSWORD_RESET, "ada@example.com", variables, NOW))
                .isInstanceOf(OutboxUnavailableException.class)
                .hasMessage("No se pudo registrar la solicitud de correo. Intentá nuevamente.")
                .hasCauseInstanceOf(DataAccessResourceFailureException.class);
    }
}
