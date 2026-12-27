package com.friendlyeshop.account.messaging.outbox;

import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailMessage;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.messaging.rabbit.publisher.AccountEmailPublisher;
import com.friendlyeshop.account.model.EmailOutbox;
import com.friendlyeshop.account.repository.EmailOutboxRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.amqp.AmqpException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxRelay {
    private static final int BATCH_SIZE = 50;

    private static final long INITIAL_BACKOFF_SECONDS = 5;

    private static final long MAX_BACKOFF_SECONDS = 300;

    private final EmailOutboxRepository emailOutboxRepository;

    private final AccountEmailPublisher accountEmailPublisher;

    public OutboxRelay(
            EmailOutboxRepository emailOutboxRepository, AccountEmailPublisher accountEmailPublisher) {
        this.emailOutboxRepository = emailOutboxRepository;
        this.accountEmailPublisher = accountEmailPublisher;
    }

    @Scheduled(fixedDelay = 2000)
    public void publishPending() {
        publishPending(Instant.now());
    }

    void publishPending(Instant now) {
        List<EmailOutbox> pending = emailOutboxRepository.findDue(now, PageRequest.of(0, BATCH_SIZE));
        for (EmailOutbox outbox : pending) {
            publish(outbox, now);
            emailOutboxRepository.save(outbox);
        }
    }

    private void publish(EmailOutbox outbox, Instant now) {
        AccountEmailMessage message = new AccountEmailMessage(
                outbox.getMessageId(),
                outbox.getTemplate(),
                outbox.getToEmail(),
                new AccountEmailVariables(
                        outbox.getActionUrl(),
                        outbox.getExpiresInMinutes(),
                        outbox.getRecipientName()));
        try {
            accountEmailPublisher.publish(message);
            outbox.markPublished(now);
        } catch (AmqpException exception) {
            outbox.registerFailure(exception.getMessage(), now.plus(backoff(outbox.getAttempts())));
        }
    }

    private static Duration backoff(int previousAttempts) {
        long seconds = Math.min(MAX_BACKOFF_SECONDS, INITIAL_BACKOFF_SECONDS * (previousAttempts + 1));
        return Duration.ofSeconds(seconds);
    }
}
