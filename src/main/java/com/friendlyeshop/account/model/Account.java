package com.friendlyeshop.account.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(name = "accounts")
public class Account {
    static final String DEFAULT_ROLE = "USER";

    @Id
    private UUID id;

    @Column(name = "google_sub", unique = true, length = 255)
    private String googleSub;

    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Column(name = "first_name", nullable = false, length = 320)
    private String firstName;

    @Column(name = "last_name", length = 80)
    private String lastName;

    @Column(length = 30)
    private String phone;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "password_hash")
    private String passwordHash;

    @Column(nullable = false, length = 40)
    private String role;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
    }

    public static Account openManual(
            String email,
            String passwordHash,
            String firstName,
            String lastName,
            String phone,
            Instant now) {
        Instant createdAt = Objects.requireNonNull(now, "now");
        Account account = baseAccount(email, firstName, createdAt);
        account.passwordHash = requireText(passwordHash, "passwordHash");
        account.lastName = requireText(lastName, "lastName");
        account.phone = phone;
        account.emailVerified = false;
        return account;
    }

    public static Account openGoogle(String googleSub, String email, String firstName, Instant now) {
        Instant createdAt = Objects.requireNonNull(now, "now");
        Account account = baseAccount(email, firstName, createdAt);
        account.googleSub = requireText(googleSub, "googleSub");
        account.emailVerified = true;
        return account;
    }

    private static Account baseAccount(String email, String firstName, Instant now) {
        Account account = new Account();
        account.id = UUID.randomUUID();
        account.email = requireText(email, "email");
        account.firstName = requireText(firstName, "firstName");
        account.role = DEFAULT_ROLE;
        account.createdAt = now;
        account.updatedAt = now;
        return account;
    }

    public void linkGoogle(String googleSub, Instant now) {
        this.googleSub = requireText(googleSub, "googleSub");
        this.emailVerified = true;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public void verifyEmail(Instant now) {
        this.emailVerified = true;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public void changePassword(String passwordHash, Instant now) {
        this.passwordHash = requireText(passwordHash, "passwordHash");
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public String composeName() {
        String first = firstName == null ? "" : firstName.strip();
        String last = lastName == null ? "" : lastName.strip();
        if (last.isEmpty()) {
            return first;
        }
        if (first.isEmpty()) {
            return last;
        }
        return first + " " + last;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }
}
