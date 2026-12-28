package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.auth.token.AccountTokenCodec;
import com.friendlyeshop.account.exception.ExpiredTokenException;
import com.friendlyeshop.account.exception.InvalidTokenException;
import com.friendlyeshop.account.model.AccountToken;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import com.friendlyeshop.account.repository.AccountTokenRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccountTokenServiceTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    private static final String RETURN_TO = "http://store.example.test";

    @Mock
    private AccountTokenRepository accountTokenRepository;

    private final AccountTokenCodec codec = new AccountTokenCodec();

    private AccountTokenService service() {
        return new AccountTokenService(accountTokenRepository, codec);
    }

    @Test
    void issueInvalidatesPreviousActiveTokensOfSameAccountAndTypeAndExpiresInFifteenMinutes() {
        UUID accountId = UUID.randomUUID();
        AccountToken previous = AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, "old-hash", RETURN_TO, NOW.minusSeconds(60));
        when(accountTokenRepository.findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(
                accountId, AccountTokenType.EMAIL_VERIFICATION))
                .thenReturn(List.of(previous));

        String rawToken = service().issue(accountId, AccountTokenType.EMAIL_VERIFICATION, RETURN_TO, NOW);

        assertThat(previous.getInvalidatedAt()).isEqualTo(NOW);
        verify(accountTokenRepository).saveAll(List.of(previous));
        ArgumentCaptor<AccountToken> saved = ArgumentCaptor.forClass(AccountToken.class);
        verify(accountTokenRepository).save(saved.capture());
        AccountToken token = saved.getValue();
        assertThat(token.getAccountId()).isEqualTo(accountId);
        assertThat(token.getType()).isEqualTo(AccountTokenType.EMAIL_VERIFICATION);
        assertThat(token.getReturnTo()).isEqualTo(RETURN_TO);
        assertThat(token.getTokenHash()).isEqualTo(codec.hash(rawToken)).isNotEqualTo(rawToken);
        assertThat(token.getExpiresAt()).isEqualTo(NOW.plus(15, ChronoUnit.MINUTES));
        assertThat(token.getCreatedAt()).isEqualTo(NOW);
        assertThat(token.getUsedAt()).isNull();
        assertThat(token.getInvalidatedAt()).isNull();
        assertThat(AccountTokenService.TOKEN_TTL_MINUTES).isEqualTo(15);
    }

    @Test
    void issueDoesNotTouchTokensOfAnotherType() {
        UUID accountId = UUID.randomUUID();
        AccountToken passwordReset = AccountToken.issue(
                accountId, AccountTokenType.PASSWORD_RESET, "reset-hash", RETURN_TO, NOW.minusSeconds(60));
        when(accountTokenRepository.findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(
                accountId, AccountTokenType.EMAIL_VERIFICATION))
                .thenReturn(List.of());

        service().issue(accountId, AccountTokenType.EMAIL_VERIFICATION, RETURN_TO, NOW);

        assertThat(passwordReset.getInvalidatedAt()).isNull();
        verify(accountTokenRepository).findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(
                accountId, AccountTokenType.EMAIL_VERIFICATION);
        verify(accountTokenRepository, never()).findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(
                accountId, AccountTokenType.PASSWORD_RESET);
        verify(accountTokenRepository, never()).saveAll(anyList());
        verify(accountTokenRepository).save(any());
    }

    @Test
    void issuePasswordResetInvalidatesPreviousResetTokens() {
        UUID accountId = UUID.randomUUID();
        AccountToken previous = AccountToken.issue(
                accountId, AccountTokenType.PASSWORD_RESET, "old-reset-hash", RETURN_TO, NOW.minusSeconds(60));
        when(accountTokenRepository.findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(
                accountId, AccountTokenType.PASSWORD_RESET))
                .thenReturn(List.of(previous));

        service().issue(accountId, AccountTokenType.PASSWORD_RESET, RETURN_TO, NOW);

        assertThat(previous.getInvalidatedAt()).isEqualTo(NOW);
        verify(accountTokenRepository).saveAll(List.of(previous));
    }

    @Test
    void consumeMarksAValidTokenAsUsedAndReturnsIt() {
        UUID accountId = UUID.randomUUID();
        String rawToken = "valid-raw-token";
        AccountToken token = AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, codec.hash(rawToken), RETURN_TO, NOW);
        when(accountTokenRepository.findByTokenHashForUpdate(codec.hash(rawToken)))
                .thenReturn(Optional.of(token));

        AccountToken consumed = service().consume(rawToken, AccountTokenType.EMAIL_VERIFICATION, NOW.plusSeconds(1));

        assertThat(consumed.getAccountId()).isEqualTo(accountId);
        assertThat(consumed.getReturnTo()).isEqualTo(RETURN_TO);
        assertThat(consumed.getUsedAt()).isEqualTo(NOW.plusSeconds(1));
        verify(accountTokenRepository).save(token);
    }

    @Test
    void consumeRejectsUnknownBlankWrongTypeUsedAndInvalidatedTokens() {
        UUID accountId = UUID.randomUUID();
        String rawToken = "raw-token";
        String hash = codec.hash(rawToken);
        when(accountTokenRepository.findByTokenHashForUpdate(hash)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().consume(rawToken, AccountTokenType.EMAIL_VERIFICATION, NOW))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("El enlace no es válido o ya fue usado.");
        assertThatThrownBy(() -> service().consume(null, AccountTokenType.EMAIL_VERIFICATION, NOW))
                .isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> service().consume(" ", AccountTokenType.EMAIL_VERIFICATION, NOW))
                .isInstanceOf(InvalidTokenException.class);

        AccountToken wrongType = AccountToken.issue(
                accountId, AccountTokenType.PASSWORD_RESET, hash, RETURN_TO, NOW);
        when(accountTokenRepository.findByTokenHashForUpdate(hash)).thenReturn(Optional.of(wrongType));
        assertThatThrownBy(() -> service().consume(rawToken, AccountTokenType.EMAIL_VERIFICATION, NOW))
                .isInstanceOf(InvalidTokenException.class);
        assertThat(wrongType.getUsedAt()).isNull();

        AccountToken used = AccountToken.issue(accountId, AccountTokenType.EMAIL_VERIFICATION, hash, RETURN_TO, NOW);
        used.markUsed(NOW);
        when(accountTokenRepository.findByTokenHashForUpdate(hash)).thenReturn(Optional.of(used));
        assertThatThrownBy(() -> service().consume(rawToken, AccountTokenType.EMAIL_VERIFICATION, NOW))
                .isInstanceOf(InvalidTokenException.class);

        AccountToken invalidated = AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, hash, RETURN_TO, NOW);
        invalidated.invalidate(NOW);
        when(accountTokenRepository.findByTokenHashForUpdate(hash)).thenReturn(Optional.of(invalidated));
        assertThatThrownBy(() -> service().consume(rawToken, AccountTokenType.EMAIL_VERIFICATION, NOW))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void consumeRejectsExpiredTokenAtOrAfterExpirationWithoutMarkingItUsed() {
        UUID accountId = UUID.randomUUID();
        String rawToken = "expired-token";
        Instant expiresAt = NOW.plus(15, ChronoUnit.MINUTES);
        AccountToken token = AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, codec.hash(rawToken), RETURN_TO, NOW);
        when(accountTokenRepository.findByTokenHashForUpdate(codec.hash(rawToken)))
                .thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service().consume(rawToken, AccountTokenType.EMAIL_VERIFICATION, expiresAt))
                .isInstanceOf(ExpiredTokenException.class)
                .hasMessage("El enlace expiró. Solicitá uno nuevo.");
        assertThat(token.getUsedAt()).isNull();
        verify(accountTokenRepository, never()).save(token);
    }
}
