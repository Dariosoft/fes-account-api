package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.in.GoogleProfileDetails;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GoogleLoginServiceTest {
    @Mock
    private AccountRepository accountRepository;

    private final Map<String, Account> accountsBySubject = new HashMap<>();

    private final Map<String, Account> accountsByEmail = new HashMap<>();

    private GoogleLoginService service;

    @BeforeEach
    void setUp() {
        service = new GoogleLoginService(new EmailNormalizer(), accountRepository);
        lenient().when(accountRepository.findByGoogleSub(any())).thenAnswer(invocation ->
                Optional.ofNullable(accountsBySubject.get(invocation.getArgument(0))));
        lenient().when(accountRepository.findByEmail(any())).thenAnswer(invocation ->
                Optional.ofNullable(accountsByEmail.get(invocation.getArgument(0))));
        lenient().when(accountRepository.save(any())).thenAnswer(invocation -> {
            remember(invocation.getArgument(0));
            return invocation.getArgument(0);
        });
    }

    @Test
    void firstLoginCreatesVerifiedGoogleAccountWithGoogleName() {
        Optional<Account> result = service.resolveAccount(
                GoogleProfileDetails.from("sub-1", " Ada@Example.COM ", "Ada Lovelace"));

        assertThat(result).isPresent();
        Account account = result.orElseThrow();
        assertThat(account.getGoogleSub()).isEqualTo("sub-1");
        assertThat(account.getEmail()).isEqualTo("ada@example.com");
        assertThat(account.getFirstName()).isEqualTo("Ada Lovelace");
        assertThat(account.getLastName()).isNull();
        assertThat(account.isEmailVerified()).isTrue();
        verify(accountRepository).save(account);
    }

    @Test
    void existingGoogleSubjectReusesItsAccountWithoutTouchingTheEmailOwner() {
        Account linked = Account.openGoogle(
                "sub-1", "linked@example.com", "Linked", Instant.now());
        remember(linked);
        Account emailOwner = Account.openManual(
                "new@example.com", "hash", "Owner", "User", null, Instant.now());
        remember(emailOwner);

        Optional<Account> result = service.resolveAccount(
                GoogleProfileDetails.from("sub-1", "new@example.com", "New Name"));

        assertThat(result).containsSame(linked);
        assertThat(linked.getEmail()).isEqualTo("linked@example.com");
        assertThat(linked.getFirstName()).isEqualTo("Linked");
        assertThat(emailOwner.getEmail()).isEqualTo("new@example.com");
        assertThat(emailOwner.getFirstName()).isEqualTo("Owner");
        assertThat(emailOwner.getLastName()).isEqualTo("User");
        assertThat(emailOwner.getGoogleSub()).isNull();
        verify(accountRepository, never()).findByEmail(any());
        verify(accountRepository, never()).save(any());
    }

    @Test
    void newGoogleSubjectLinksAndVerifiesExistingManualAccountByEmail() {
        Account manual = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, Instant.now());
        remember(manual);

        Optional<Account> result = service.resolveAccount(
                GoogleProfileDetails.from("sub-new", " Ada@Example.COM ", "Ignored Google Name"));

        assertThat(result).containsSame(manual);
        assertThat(manual.getGoogleSub()).isEqualTo("sub-new");
        assertThat(manual.isEmailVerified()).isTrue();
        assertThat(manual.getEmail()).isEqualTo("ada@example.com");
        assertThat(manual.getPasswordHash()).isEqualTo("hash");
        assertThat(manual.getFirstName()).isEqualTo("Ada");
        assertThat(manual.getLastName()).isEqualTo("Lovelace");
        verify(accountRepository).save(manual);
    }

    @Test
    void newGoogleSubjectDoesNotOverwriteAccountLinkedToAnotherGoogleSubject() {
        Account existing = Account.openGoogle(
                "other-sub", "ada@example.com", "Ada", Instant.now());
        remember(existing);

        Optional<Account> result = service.resolveAccount(
                GoogleProfileDetails.from("sub-new", "ada@example.com", "Ada"));

        assertThat(result).isEmpty();
        assertThat(existing.getGoogleSub()).isEqualTo("other-sub");
        assertThat(existing.getEmail()).isEqualTo("ada@example.com");
        verify(accountRepository, never()).save(any());
    }

    private void remember(Account account) {
        if (account.getGoogleSub() != null) {
            accountsBySubject.put(account.getGoogleSub(), account);
        }
        accountsByEmail.put(account.getEmail(), account);
    }
}
