package com.friendlyeshop.account.messaging.outbox;

import com.friendlyeshop.account.constants.EmailMessaging;
import com.friendlyeshop.account.exception.OutboxUnavailableException;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.model.EmailOutbox;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.EmailOutboxRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

@Component
public class EmailOutboxWriter {
    private final EmailOutboxRepository emailOutboxRepository;

    public EmailOutboxWriter(EmailOutboxRepository emailOutboxRepository) {
        this.emailOutboxRepository = emailOutboxRepository;
    }

    public void enqueue(EmailTemplate template, String to, AccountEmailVariables variables, Instant now) {
        EmailOutbox outbox = EmailOutbox.pending(
                UUID.randomUUID(),
                template,
                to,
                variables.actionUrl(),
                variables.expiresInMinutes(),
                variables.recipientName(),
                EmailMessaging.ROUTING_KEY,
                now);
        try {
            emailOutboxRepository.saveAndFlush(outbox);
        } catch (DataAccessException exception) {
            throw new OutboxUnavailableException(exception);
        }
    }
}
