package com.friendlyeshop.account.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@ExtendWith(MockitoExtension.class)
class AccountUserDetailsServiceTest {
    @Mock
    private AccountRepository accountRepository;

    private AccountUserDetailsService service() {
        return new AccountUserDetailsService(accountRepository, new EmailNormalizer());
    }

    @Test
    void normalizesEmailAndReturnsUserDetails() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, Instant.now());
        when(accountRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(account));

        UserDetails details = service().loadUserByUsername("  Ada@Example.COM ");

        assertThat(details).isInstanceOf(AccountUserDetails.class);
        assertThat(details.getUsername()).isEqualTo("ada@example.com");
        assertThat(details.getPassword()).isEqualTo("hash");
        assertThat(details.isEnabled()).isFalse();
    }

    @Test
    void missingAccountThrowsUsernameNotFound() {
        when(accountRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().loadUserByUsername("missing@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void accountWithoutPasswordThrowsUsernameNotFound() {
        Account google = Account.openGoogle("sub", "google@example.com", "Google", Instant.now());
        when(accountRepository.findByEmail("google@example.com")).thenReturn(Optional.of(google));

        assertThatThrownBy(() -> service().loadUserByUsername("google@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
