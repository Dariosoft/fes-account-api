package com.friendlyeshop.account.security;

import static org.assertj.core.api.Assertions.assertThat;
import com.friendlyeshop.account.model.Account;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountUserDetailsTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Test
    void mapsVerifiedAccountFieldsAndRoleAuthority() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);
        account.verifyEmail(NOW);
        UUID accountId = account.getId();

        AccountUserDetails details = AccountUserDetails.from(account);

        assertThat(details.getAccountId()).isEqualTo(accountId);
        assertThat(details.getEmail()).isEqualTo("ada@example.com");
        assertThat(details.getName()).isEqualTo("Ada Lovelace");
        assertThat(details.getUsername()).isEqualTo("ada@example.com");
        assertThat(details.getPassword()).isEqualTo("hash");
        assertThat(details.isEnabled()).isTrue();
        assertThat(details.isAccountNonExpired()).isTrue();
        assertThat(details.isAccountNonLocked()).isTrue();
        assertThat(details.isCredentialsNonExpired()).isTrue();
        assertThat(details.getAuthorities())
                .extracting(authority -> authority.getAuthority())
                .containsExactly("ROLE_USER");
    }

    @Test
    void unverifiedAccountIsDisabled() {
        Account account = Account.openManual(
                "ada@example.com", "hash", "Ada", "Lovelace", null, NOW);

        AccountUserDetails details = AccountUserDetails.from(account);

        assertThat(details.isEnabled()).isFalse();
    }

    @Test
    void googleAccountNameWithoutLastNameUsesFirstName() {
        Account account = Account.openGoogle("sub", "ada@example.com", "Ada Lovelace", NOW);

        AccountUserDetails details = AccountUserDetails.from(account);

        assertThat(details.getName()).isEqualTo("Ada Lovelace");
        assertThat(details.isEnabled()).isTrue();
        assertThat(details.getPassword()).isNull();
    }
}
