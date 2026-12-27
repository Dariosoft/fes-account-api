package com.friendlyeshop.account.service;

import com.friendlyeshop.account.exception.EmailNotVerifiedException;
import com.friendlyeshop.account.exception.InvalidCredentialsException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Session;
import com.friendlyeshop.account.model.dto.out.SessionResponse;
import com.friendlyeshop.account.model.dto.request.LoginRequest;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManualLoginService {
    private final AccountRepository accountRepository;

    private final PasswordEncoder passwordEncoder;

    private final SessionService sessionService;

    private final EmailNormalizer emailNormalizer;

    public ManualLoginService(
            AccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            SessionService sessionService,
            EmailNormalizer emailNormalizer) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
        this.emailNormalizer = emailNormalizer;
    }

    @Transactional
    public LoginResult login(LoginRequest request) {
        String email = emailNormalizer.normalize(request.email());
        Account account = accountRepository.findByEmail(email)
                .orElseThrow(InvalidCredentialsException::new);
        if (account.getPasswordHash() == null
                || request.password() == null
                || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (!account.isEmailVerified()) {
            throw new EmailNotVerifiedException();
        }
        Session session = sessionService.open(account.getId());
        SessionResponse response = SessionResponse.authenticated(
                account.getId(), account.getEmail(), account.composeName());
        return new LoginResult(response, session.getId());
    }

    public record LoginResult(SessionResponse response, UUID sessionId) {
    }
}
