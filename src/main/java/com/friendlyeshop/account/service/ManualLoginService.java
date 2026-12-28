package com.friendlyeshop.account.service;

import com.friendlyeshop.account.exception.EmailNotVerifiedException;
import com.friendlyeshop.account.exception.InvalidCredentialsException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.dto.request.LoginRequest;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.validation.EmailNormalizer;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManualLoginService {
    private final AuthenticationManager authenticationManager;

    private final AccountRepository accountRepository;

    private final EmailNormalizer emailNormalizer;

    public ManualLoginService(
            AuthenticationManager authenticationManager,
            AccountRepository accountRepository,
            EmailNormalizer emailNormalizer) {
        this.authenticationManager = authenticationManager;
        this.accountRepository = accountRepository;
        this.emailNormalizer = emailNormalizer;
    }

    @Transactional(readOnly = true)
    public Account login(LoginRequest request) {
        String email = emailNormalizer.normalize(request.email());
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
        } catch (DisabledException exception) {
            throw new EmailNotVerifiedException();
        } catch (AuthenticationException exception) {
            throw new InvalidCredentialsException();
        }
        if (!(authentication.getPrincipal() instanceof AccountUserDetails principal)) {
            throw new InvalidCredentialsException();
        }
        return accountRepository.findById(principal.getAccountId())
                .orElseThrow(InvalidCredentialsException::new);
    }
}
