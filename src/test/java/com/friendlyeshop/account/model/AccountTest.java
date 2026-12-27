package com.friendlyeshop.account.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AccountTest {
    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Test
    void openManualCreatesAnUnverifiedAccountWithoutGoogleSubject() {
        Account account = Account.openManual(
                "ada@example.com", "bcrypt-hash", "Ada", "Lovelace", "+54 11 5555", NOW);

        assertThat(account.getId()).isNotNull();
        assertThat(account.getGoogleSub()).isNull();
        assertThat(account.getEmail()).isEqualTo("ada@example.com");
        assertThat(account.getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(account.getFirstName()).isEqualTo("Ada");
        assertThat(account.getLastName()).isEqualTo("Lovelace");
        assertThat(account.getPhone()).isEqualTo("+54 11 5555");
        assertThat(account.isEmailVerified()).isFalse();
        assertThat(account.getRole()).isEqualTo("USER");
        assertThat(account.getCreatedAt()).isEqualTo(NOW);
        assertThat(account.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void openGoogleCreatesAVerifiedAccountWithNullLastName() {
        Account account = Account.openGoogle("google-sub-1", "ada@example.com", "Ada Lovelace", NOW);

        assertThat(account.getGoogleSub()).isEqualTo("google-sub-1");
        assertThat(account.getEmail()).isEqualTo("ada@example.com");
        assertThat(account.getFirstName()).isEqualTo("Ada Lovelace");
        assertThat(account.getLastName()).isNull();
        assertThat(account.isEmailVerified()).isTrue();
    }

    @Test
    void linkGoogleSetsTheSubjectAndVerifiesTheEmail() {
        Account account = Account.openManual("ada@example.com", "hash", "Ada", "Lovelace", null, NOW);

        account.linkGoogle("google-sub-1", NOW.plusSeconds(60));

        assertThat(account.getGoogleSub()).isEqualTo("google-sub-1");
        assertThat(account.isEmailVerified()).isTrue();
        assertThat(account.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void verifyEmailMarksTheAccountAsVerified() {
        Account account = Account.openManual("ada@example.com", "hash", "Ada", "Lovelace", null, NOW);

        account.verifyEmail(NOW.plusSeconds(30));

        assertThat(account.isEmailVerified()).isTrue();
        assertThat(account.getUpdatedAt()).isEqualTo(NOW.plusSeconds(30));
    }

    @Test
    void changePasswordReplacesTheHashAndKeepsTheGoogleSubject() {
        Account account = Account.openGoogle("sub", "ada@example.com", "Ada", NOW);

        account.changePassword("new-hash", NOW.plusSeconds(90));

        assertThat(account.getPasswordHash()).isEqualTo("new-hash");
        assertThat(account.getGoogleSub()).isEqualTo("sub");
        assertThat(account.getUpdatedAt()).isEqualTo(NOW.plusSeconds(90));
    }

    @Test
    void composeNameJoinsFirstNameAndLastNameWithoutExtraSpaces() {
        Account withLastName = Account.openManual(
                "ada@example.com", "hash", " Ada ", " Lovelace ", null, NOW);
        Account withoutLastName = Account.openGoogle("sub", "ada@example.com", "Ada", NOW);

        assertThat(withLastName.composeName()).isEqualTo("Ada Lovelace");
        assertThat(withoutLastName.composeName()).isEqualTo("Ada");
    }

    @Test
    void rejectsBlankRequiredValues() {
        assertThatThrownBy(() -> Account.openGoogle(" ", "a@example.com", "Ada", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Account.openManual("a@example.com", " ", "Ada", "Lovelace", null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Account.openManual("a@example.com", "hash", "Ada", " ", null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
