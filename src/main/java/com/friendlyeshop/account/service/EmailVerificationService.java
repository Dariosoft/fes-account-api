package com.friendlyeshop.account.service;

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
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmailVerificationService {
    private final AccountTokenService accountTokenService;

    private final AccountRepository accountRepository;

    private final SessionService sessionService;

    private final EmailLinkBuilder emailLinkBuilder;

    private final EmailOutboxWriter emailOutboxWriter;

    private final EmailNormalizer emailNormalizer;

    private final ReturnToValidator returnToValidator;

    public EmailVerificationService(
            AccountTokenService accountTokenService,
            AccountRepository accountRepository,
            SessionService sessionService,
            EmailLinkBuilder emailLinkBuilder,
            EmailOutboxWriter emailOutboxWriter,
            EmailNormalizer emailNormalizer,
            ReturnToValidator returnToValidator) {
        this.accountTokenService = accountTokenService;
        this.accountRepository = accountRepository;
        this.sessionService = sessionService;
        this.emailLinkBuilder = emailLinkBuilder;
        this.emailOutboxWriter = emailOutboxWriter;
        this.emailNormalizer = emailNormalizer;
        this.returnToValidator = returnToValidator;
    }

    @Transactional
    public FlowResult verify(String rawToken) {
        Instant now = Instant.now();
        AccountToken token = accountTokenService.consume(
                rawToken, AccountTokenType.EMAIL_VERIFICATION, now);
        Account account = accountRepository.findById(token.getAccountId())
                .orElseThrow(AccountNotFoundException::new);
        account.verifyEmail(now);
        accountRepository.save(account);
        Session session = sessionService.open(account.getId());
        return new FlowResult(token.getReturnTo(), session.getId());
    }

    @Transactional
    public void resend(String rawEmail, String returnTo) {
        String email = emailNormalizer.normalize(rawEmail);
        String allowedReturnTo = returnToValidator.requireAllowed(returnTo);
        Optional<Account> account = accountRepository.findByEmail(email)
                .filter(existing -> !existing.isEmailVerified());
        account.ifPresent(existing -> enqueueVerification(existing, allowedReturnTo));
    }

    private void enqueueVerification(Account account, String returnTo) {
        Instant now = Instant.now();
        String rawToken = accountTokenService.issue(
                account.getId(), AccountTokenType.EMAIL_VERIFICATION, returnTo, now);
        AccountEmailVariables variables = new AccountEmailVariables(
                emailLinkBuilder.verifyEmail(returnTo, rawToken),
                AccountTokenService.TOKEN_TTL_MINUTES,
                account.composeName());
        emailOutboxWriter.enqueue(
                EmailTemplate.ACCOUNT_VERIFICATION, account.getEmail(), variables, now);
    }
}
