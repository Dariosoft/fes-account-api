package com.friendlyeshop.account.service;

import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.in.GoogleProfileDetails;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GoogleLoginService {
    private final EmailNormalizer emailNormalizer;

    private final AccountRepository accountRepository;

    public GoogleLoginService(EmailNormalizer emailNormalizer, AccountRepository accountRepository) {
        this.emailNormalizer = emailNormalizer;
        this.accountRepository = accountRepository;
    }

    @Transactional
    public Optional<Account> resolveAccount(GoogleProfileDetails profile) {
        Optional<Account> linked = accountRepository.findByGoogleSub(profile.subject());
        if (linked.isPresent()) {
            return linked;
        }
        String email = emailNormalizer.normalize(profile.email());
        Optional<Account> existing = accountRepository.findByEmail(email);
        if (existing.isPresent()) {
            return linkExisting(existing.get(), profile.subject());
        }
        Account created = Account.openGoogle(profile.subject(), email, profile.name(), Instant.now());
        return Optional.of(accountRepository.save(created));
    }

    private Optional<Account> linkExisting(Account account, String googleSub) {
        if (account.getGoogleSub() != null) {
            return Optional.empty();
        }
        account.linkGoogle(googleSub, Instant.now());
        return Optional.of(accountRepository.save(account));
    }
}
