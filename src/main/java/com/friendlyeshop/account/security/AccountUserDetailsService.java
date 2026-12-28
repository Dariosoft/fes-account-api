package com.friendlyeshop.account.security;

import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AccountUserDetailsService implements UserDetailsService {
    private final AccountRepository accountRepository;

    private final EmailNormalizer emailNormalizer;

    public AccountUserDetailsService(AccountRepository accountRepository, EmailNormalizer emailNormalizer) {
        this.accountRepository = accountRepository;
        this.emailNormalizer = emailNormalizer;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String email = emailNormalizer.normalize(username);
        return accountRepository.findByEmail(email)
                .filter(account -> account.getPasswordHash() != null)
                .map(AccountUserDetails::from)
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
    }
}
