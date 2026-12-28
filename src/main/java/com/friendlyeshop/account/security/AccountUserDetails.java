package com.friendlyeshop.account.security;

import com.friendlyeshop.account.model.Account;
import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public final class AccountUserDetails implements UserDetails, Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private static final String ROLE_PREFIX = "ROLE_";

    private final UUID accountId;

    private final String email;

    private final String name;

    private final String passwordHash;

    private final boolean emailVerified;

    private final List<GrantedAuthority> authorities;

    private AccountUserDetails(Account account) {
        this.accountId = account.getId();
        this.email = account.getEmail();
        this.name = account.composeName();
        this.passwordHash = account.getPasswordHash();
        this.emailVerified = account.isEmailVerified();
        this.authorities = List.of(new SimpleGrantedAuthority(ROLE_PREFIX + account.getRole()));
    }

    public static AccountUserDetails from(Account account) {
        return new AccountUserDetails(account);
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    @Override
    public List<GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return emailVerified;
    }
}
