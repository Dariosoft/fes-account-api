package com.friendlyeshop.account.service;

import com.friendlyeshop.account.client.oauth.GoogleOAuthClient;
import com.friendlyeshop.account.client.oauth.OAuthStateCodec;
import com.friendlyeshop.account.constants.LoginRedirects;
import com.friendlyeshop.account.constants.OAuthParameters;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.dto.in.GoogleProfileDetails;
import com.friendlyeshop.account.model.dto.out.CompletedLoginResponse;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import com.friendlyeshop.account.validation.ReturnToValidator;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class GoogleLoginService {
    private final ReturnToValidator returnToValidator;

    private final EmailNormalizer emailNormalizer;

    private final GoogleOAuthClient googleOAuthClient;

    private final AccountRepository accountRepository;

    private final SessionService sessionService;

    public GoogleLoginService(
            ReturnToValidator returnToValidator,
            EmailNormalizer emailNormalizer,
            GoogleOAuthClient googleOAuthClient,
            AccountRepository accountRepository,
            SessionService sessionService) {
        this.returnToValidator = returnToValidator;
        this.emailNormalizer = emailNormalizer;
        this.googleOAuthClient = googleOAuthClient;
        this.accountRepository = accountRepository;
        this.sessionService = sessionService;
    }

    public Optional<String> start(String returnTo) {
        if (!returnToValidator.isAllowed(returnTo)) {
            return Optional.empty();
        }
        return Optional.of(googleOAuthClient.authorizationUrl(OAuthStateCodec.encode(returnTo)));
    }

    @Transactional
    public CompletedLoginResponse complete(String code, String state) {
        Optional<String> returnTo = OAuthStateCodec.returnTo(state);
        if (returnTo.isEmpty()) {
            return CompletedLoginResponse.failed(LoginRedirects.FALLBACK_URL);
        }
        String destination = returnTo.get();
        Optional<GoogleProfileDetails> profile = googleOAuthClient.exchangeCode(code);
        if (profile.isEmpty()) {
            return CompletedLoginResponse.failed(withLoginError(destination));
        }
        Optional<Account> account = resolveAccount(profile.get());
        if (account.isEmpty()) {
            return CompletedLoginResponse.failed(withLoginError(destination));
        }
        Session session = sessionService.open(account.get().getId());
        return CompletedLoginResponse.opened(destination, session.getId());
    }

    private Optional<Account> resolveAccount(GoogleProfileDetails profile) {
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

    private static String withLoginError(String returnTo) {
        return UriComponentsBuilder.fromUriString(returnTo)
                .queryParam(OAuthParameters.LOGIN_ERROR, OAuthParameters.LOGIN_ERROR_VALUE)
                .build(true)
                .toUriString();
    }
}
