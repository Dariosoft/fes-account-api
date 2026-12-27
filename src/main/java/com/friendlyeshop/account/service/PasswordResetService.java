package com.friendlyeshop.account.service;

import com.friendlyeshop.account.auth.password.PasswordPolicy;
import com.friendlyeshop.account.exception.AccountNotFoundException;
import com.friendlyeshop.account.messaging.outbox.EmailOutboxWriter;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.AccountToken;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import com.friendlyeshop.account.validation.ReturnToValidator;
import java.time.Instant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordResetService {
    private final AccountTokenService accountTokenService;

    private final AccountRepository accountRepository;

    private final SessionService sessionService;

    private final PasswordEncoder passwordEncoder;

    private final PasswordPolicy passwordPolicy;

    private final EmailLinkBuilder emailLinkBuilder;

    private final EmailOutboxWriter emailOutboxWriter;

    private final EmailNormalizer emailNormalizer;

    private final ReturnToValidator returnToValidator;

    public PasswordResetService(
            AccountTokenService accountTokenService,
            AccountRepository accountRepository,
            SessionService sessionService,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            EmailLinkBuilder emailLinkBuilder,
            EmailOutboxWriter emailOutboxWriter,
            EmailNormalizer emailNormalizer,
            ReturnToValidator returnToValidator) {
        this.accountTokenService = accountTokenService;
        this.accountRepository = accountRepository;
        this.sessionService = sessionService;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.emailLinkBuilder = emailLinkBuilder;
        this.emailOutboxWriter = emailOutboxWriter;
        this.emailNormalizer = emailNormalizer;
        this.returnToValidator = returnToValidator;
    }

    @Transactional
    public void forgot(String rawEmail, String returnTo) {
        String email = emailNormalizer.normalize(rawEmail);
        String allowedReturnTo = returnToValidator.requireAllowed(returnTo);
        Account account = accountRepository.findByEmail(email)
                .orElseThrow(AccountNotFoundException::new);
        Instant now = Instant.now();
        String rawToken = accountTokenService.issue(
                account.getId(), AccountTokenType.PASSWORD_RESET, allowedReturnTo, now);
        AccountEmailVariables variables = new AccountEmailVariables(
                emailLinkBuilder.resetPassword(allowedReturnTo, rawToken),
                AccountTokenService.TOKEN_TTL_MINUTES,
                account.composeName());
        emailOutboxWriter.enqueue(
                EmailTemplate.PASSWORD_RESET, account.getEmail(), variables, now);
    }

    @Transactional
    public FlowResult reset(String rawToken, String newPassword) {
        passwordPolicy.validate(newPassword);
        Instant now = Instant.now();
        AccountToken token = accountTokenService.consume(
                rawToken, AccountTokenType.PASSWORD_RESET, now);
        Account account = accountRepository.findById(token.getAccountId())
                .orElseThrow(AccountNotFoundException::new);
        account.changePassword(passwordEncoder.encode(newPassword), now);
        account.verifyEmail(now);
        accountRepository.save(account);
        Session session = sessionService.open(account.getId());
        return new FlowResult(token.getReturnTo(), session.getId());
    }
}
