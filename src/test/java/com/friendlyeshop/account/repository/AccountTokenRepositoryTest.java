package com.friendlyeshop.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.auth.token.AccountTokenCodec;
import com.friendlyeshop.account.exception.InvalidTokenException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.AccountToken;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import com.friendlyeshop.account.service.AccountTokenService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class AccountTokenRepositoryTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountTokenRepository accountTokenRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void persistsDatesAndStateAndFindsByHashWithLock() {
        UUID accountId = seedAccount("token-hash@example.com").getId();
        AccountToken token = AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, "hash-1", "http://store.example.test", NOW);

        accountTokenRepository.saveAndFlush(token);

        AccountToken found = accountTokenRepository.findByTokenHashForUpdate("hash-1").orElseThrow();
        assertThat(found.getId()).isEqualTo(token.getId());
        assertThat(found.getAccountId()).isEqualTo(accountId);
        assertThat(found.getType()).isEqualTo(AccountTokenType.EMAIL_VERIFICATION);
        assertThat(found.getReturnTo()).isEqualTo("http://store.example.test");
        assertThat(found.getCreatedAt()).isEqualTo(NOW);
        assertThat(found.getExpiresAt()).isEqualTo(NOW.plusSeconds(15 * 60));
        assertThat(found.getUsedAt()).isNull();
        assertThat(found.getInvalidatedAt()).isNull();
        assertThat(found.isActive(NOW)).isTrue();

        found.markUsed(NOW.plusSeconds(10));
        found.invalidate(NOW.plusSeconds(20));
        accountTokenRepository.saveAndFlush(found);

        AccountToken updated = accountTokenRepository.findById(token.getId()).orElseThrow();
        assertThat(updated.getUsedAt()).isEqualTo(NOW.plusSeconds(10));
        assertThat(updated.getInvalidatedAt()).isEqualTo(NOW.plusSeconds(20));
        assertThat(updated.isActive(NOW.plusSeconds(30))).isFalse();
    }

    @Test
    void rejectsDuplicateTokenHash() {
        UUID accountId = seedAccount("unique-hash@example.com").getId();
        accountTokenRepository.saveAndFlush(AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, "same-hash", "http://store.example.test", NOW));

        AccountToken duplicate = AccountToken.issue(
                accountId, AccountTokenType.PASSWORD_RESET, "same-hash", "http://panel.example.test", NOW);

        assertThatThrownBy(() -> accountTokenRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findsOnlyActiveTokensForAccountAndType() {
        UUID accountId = seedAccount("active-tokens@example.com").getId();
        UUID otherAccountId = seedAccount("other-tokens@example.com").getId();
        AccountToken active = AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, "active", "http://store.example.test", NOW);
        AccountToken used = AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, "used", "http://store.example.test", NOW);
        used.markUsed(NOW);
        AccountToken invalidated = AccountToken.issue(
                accountId, AccountTokenType.EMAIL_VERIFICATION, "invalidated", "http://store.example.test", NOW);
        invalidated.invalidate(NOW);
        AccountToken otherType = AccountToken.issue(
                accountId, AccountTokenType.PASSWORD_RESET, "other-type", "http://store.example.test", NOW);
        AccountToken otherAccount = AccountToken.issue(
                otherAccountId, AccountTokenType.EMAIL_VERIFICATION, "other-account",
                "http://store.example.test", NOW);
        accountTokenRepository.saveAllAndFlush(List.of(active, used, invalidated, otherType, otherAccount));

        assertThat(accountTokenRepository
                .findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(
                        accountId, AccountTokenType.EMAIL_VERIFICATION))
                .extracting(AccountToken::getId)
                .containsExactly(active.getId());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentConsumptionOnlySucceedsOnce() throws Exception {
        Account account = seedAccount("concurrent@example.com");
        String rawToken = "concurrent-raw-token";
        AccountTokenCodec codec = new AccountTokenCodec();
        Instant now = Instant.now();
        AccountToken token = AccountToken.issue(
                account.getId(), AccountTokenType.EMAIL_VERIFICATION, codec.hash(rawToken),
                "http://store.example.test", now);
        accountTokenRepository.saveAndFlush(token);

        AccountTokenService service = new AccountTokenService(accountTokenRepository, codec);
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> attempt = () -> {
            ready.countDown();
            start.await();
            try {
                transactionTemplate.executeWithoutResult(status ->
                        service.consume(rawToken, AccountTokenType.EMAIL_VERIFICATION, now.plusSeconds(1)));
                return true;
            } catch (InvalidTokenException exception) {
                return false;
            }
        };
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(attempt);
            Future<Boolean> second = executor.submit(attempt);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            Boolean firstResult = first.get(10, TimeUnit.SECONDS);
            Boolean secondResult = second.get(10, TimeUnit.SECONDS);
            assertThat(List.of(firstResult, secondResult)).containsExactlyInAnyOrder(true, false);
            AccountToken stored = accountTokenRepository.findById(token.getId()).orElseThrow();
            assertThat(stored.getUsedAt()).isNotNull();
        } finally {
            executor.shutdownNow();
            accountTokenRepository.deleteAll();
            accountRepository.deleteAll();
        }
    }

    private Account seedAccount(String email) {
        return accountRepository.saveAndFlush(Account.openManual(email, "hash", "Ada", "Lovelace", null, NOW));
    }
}
