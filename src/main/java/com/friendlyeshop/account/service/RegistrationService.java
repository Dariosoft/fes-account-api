package com.friendlyeshop.account.service;

import com.friendlyeshop.account.auth.password.PasswordPolicy;
import com.friendlyeshop.account.exception.EmailAlreadyExistsException;
import com.friendlyeshop.account.messaging.outbox.EmailOutboxWriter;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.out.ReturnToResponse;
import com.friendlyeshop.account.model.dto.request.RegisterRequest;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.AccountDataValidator;
import com.friendlyeshop.account.validation.ReturnToValidator;
import java.time.Instant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {
    private final AccountRepository accountRepository;

    private final PasswordEncoder passwordEncoder;

    private final AccountTokenService accountTokenService;

    private final EmailLinkBuilder emailLinkBuilder;

    private final EmailOutboxWriter emailOutboxWriter;

    private final AccountDataValidator accountDataValidator;

    private final PasswordPolicy passwordPolicy;

    private final ReturnToValidator returnToValidator;

    public RegistrationService(
            AccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            AccountTokenService accountTokenService,
            EmailLinkBuilder emailLinkBuilder,
            EmailOutboxWriter emailOutboxWriter,
            AccountDataValidator accountDataValidator,
            PasswordPolicy passwordPolicy,
            ReturnToValidator returnToValidator) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.accountTokenService = accountTokenService;
        this.emailLinkBuilder = emailLinkBuilder;
        this.emailOutboxWriter = emailOutboxWriter;
        this.accountDataValidator = accountDataValidator;
        this.passwordPolicy = passwordPolicy;
        this.returnToValidator = returnToValidator;
    }

    @Transactional
    public ReturnToResponse register(RegisterRequest request) {
        AccountDataValidator.AccountData data = accountDataValidator.validate(
                request.email(), request.firstName(), request.lastName(), request.phone());
        passwordPolicy.validate(request.password());
        String returnTo = returnToValidator.requireAllowed(request.returnTo());
        if (accountRepository.existsByEmail(data.email())) {
            throw new EmailAlreadyExistsException();
        }
        Instant now = Instant.now();
        Account account = Account.openManual(
                data.email(),
                passwordEncoder.encode(request.password()),
                data.firstName(),
                data.lastName(),
                data.phone(),
                now);
        Account savedAccount = accountRepository.save(account);
        String rawToken = accountTokenService.issue(
                savedAccount.getId(), AccountTokenType.EMAIL_VERIFICATION, returnTo, now);
        AccountEmailVariables variables = new AccountEmailVariables(
                emailLinkBuilder.verifyEmail(returnTo, rawToken),
                AccountTokenService.TOKEN_TTL_MINUTES,
                savedAccount.composeName());
        emailOutboxWriter.enqueue(
                EmailTemplate.ACCOUNT_VERIFICATION, savedAccount.getEmail(), variables, now);
        return ReturnToResponse.from(returnTo);
    }
}
