package com.friendlyeshop.account.service;

import com.friendlyeshop.account.auth.token.AccountTokenCodec;
import com.friendlyeshop.account.exception.ExpiredTokenException;
import com.friendlyeshop.account.exception.InvalidTokenException;
import com.friendlyeshop.account.model.AccountToken;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import com.friendlyeshop.account.repository.AccountTokenRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountTokenService {
    public static final int TOKEN_TTL_MINUTES = AccountToken.TTL_MINUTES;

    private final AccountTokenRepository accountTokenRepository;

    private final AccountTokenCodec accountTokenCodec;

    public AccountTokenService(
            AccountTokenRepository accountTokenRepository, AccountTokenCodec accountTokenCodec) {
        this.accountTokenRepository = accountTokenRepository;
        this.accountTokenCodec = accountTokenCodec;
    }

    @Transactional
    public String issue(UUID accountId, AccountTokenType type, String returnTo, Instant now) {
        List<AccountToken> activeTokens = accountTokenRepository
                .findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(accountId, type);
        for (AccountToken activeToken : activeTokens) {
            activeToken.invalidate(now);
        }
        if (!activeTokens.isEmpty()) {
            accountTokenRepository.saveAll(activeTokens);
        }
        String rawToken = accountTokenCodec.generate();
        AccountToken token = AccountToken.issue(
                accountId, type, accountTokenCodec.hash(rawToken), returnTo, now);
        accountTokenRepository.save(token);
        return rawToken;
    }

    @Transactional
    public AccountToken consume(String rawToken, AccountTokenType expectedType, Instant now) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidTokenException();
        }
        AccountToken token = accountTokenRepository
                .findByTokenHashForUpdate(accountTokenCodec.hash(rawToken))
                .orElseThrow(InvalidTokenException::new);
        if (token.getType() != expectedType
                || token.getUsedAt() != null
                || token.getInvalidatedAt() != null) {
            throw new InvalidTokenException();
        }
        if (!now.isBefore(token.getExpiresAt())) {
            throw new ExpiredTokenException();
        }
        token.markUsed(now);
        accountTokenRepository.save(token);
        return token;
    }
}
