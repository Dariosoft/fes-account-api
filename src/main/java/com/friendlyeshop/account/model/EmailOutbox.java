package com.friendlyeshop.account.model;

import com.friendlyeshop.account.model.enums.EmailTemplate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(name = "email_outbox")
public class EmailOutbox {
    private static final int ERROR_MAX_LENGTH = 1000;

    @Id
    private UUID id;

    @Column(name = "message_id", nullable = false, unique = true)
    private UUID messageId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EmailTemplate template;

    @Column(name = "to_email", nullable = false, length = 320)
    private String toEmail;

    @Column(name = "action_url", length = 1000)
    private String actionUrl;

    @Column(name = "expires_in_minutes", nullable = false)
    private int expiresInMinutes;

    @Column(name = "recipient_name", nullable = false, length = 320)
    private String recipientName;

    @Column(name = "routing_key", nullable = false, length = 100)
    private String routingKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    protected EmailOutbox() {
    }

    public static EmailOutbox pending(
            UUID messageId,
            EmailTemplate template,
            String toEmail,
            String actionUrl,
            int expiresInMinutes,
            String recipientName,
            String routingKey,
            Instant now) {
        Instant createdAt = Objects.requireNonNull(now, "now");
        EmailOutbox outbox = new EmailOutbox();
        outbox.id = UUID.randomUUID();
        outbox.messageId = Objects.requireNonNull(messageId, "messageId");
        outbox.template = Objects.requireNonNull(template, "template");
        outbox.toEmail = requireText(toEmail, "toEmail");
        outbox.actionUrl = actionUrl;
        outbox.expiresInMinutes = expiresInMinutes;
        outbox.recipientName = requireText(recipientName, "recipientName");
        outbox.routingKey = requireText(routingKey, "routingKey");
        outbox.createdAt = createdAt;
        outbox.attempts = 0;
        outbox.nextAttemptAt = createdAt;
        return outbox;
    }

    public void markPublished(Instant now) {
        this.publishedAt = Objects.requireNonNull(now, "now");
        this.actionUrl = null;
    }

    public void registerFailure(String error, Instant nextAttemptAt) {
        this.attempts++;
        this.lastError = truncate(error);
        this.nextAttemptAt = Objects.requireNonNull(nextAttemptAt, "nextAttemptAt");
    }

    private static String truncate(String error) {
        if (error == null || error.length() <= ERROR_MAX_LENGTH) {
            return error;
        }
        return error.substring(0, ERROR_MAX_LENGTH);
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }
}
