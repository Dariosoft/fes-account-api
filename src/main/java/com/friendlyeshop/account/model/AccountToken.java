package com.friendlyeshop.account.model;

import com.friendlyeshop.account.model.enums.AccountTokenType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(name = "account_tokens")
public class AccountToken {
    public static final int TTL_MINUTES = 15;

    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AccountTokenType type;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "return_to", nullable = false, length = 1000)
    private String returnTo;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    protected AccountToken() {
    }

    public static AccountToken issue(
            UUID accountId,
            AccountTokenType type,
            String tokenHash,
            String returnTo,
            Instant now) {
        Instant createdAt = Objects.requireNonNull(now, "now");
        AccountToken token = new AccountToken();
        token.id = UUID.randomUUID();
        token.accountId = Objects.requireNonNull(accountId, "accountId");
        token.type = Objects.requireNonNull(type, "type");
        token.tokenHash = requireText(tokenHash, "tokenHash");
        token.returnTo = requireText(returnTo, "returnTo");
        token.createdAt = createdAt;
        token.expiresAt = createdAt.plus(TTL_MINUTES, ChronoUnit.MINUTES);
        return token;
    }

    public void invalidate(Instant now) {
        if (invalidatedAt == null) {
            invalidatedAt = Objects.requireNonNull(now, "now");
        }
    }

    public void markUsed(Instant now) {
        if (usedAt == null) {
            usedAt = Objects.requireNonNull(now, "now");
        }
    }

    public boolean isActive(Instant now) {
        return usedAt == null && invalidatedAt == null && Objects.requireNonNull(now, "now").isBefore(expiresAt);
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }
}
