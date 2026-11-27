package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.dto.LoginRequest;
import com.wjlogistics.backend.identity.application.dto.AuthenticationResponse;
import com.wjlogistics.backend.identity.application.exception.InvalidCredentialsException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class AuthenticationService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final UserRepository userRepository;

    private final PasswordService passwordService;

    private final AuthenticationTimingGuard timingGuard;

    private final AuthenticationTransactionService transactionService;

    public AuthenticationService(
            UserRepository userRepository,
            PasswordService passwordService,
            AuthenticationTimingGuard timingGuard,
            AuthenticationTransactionService transactionService
    ) {

        this.userRepository = Objects.requireNonNull(
                userRepository,
                "User repository is required"
        );

        this.passwordService = Objects.requireNonNull(
                passwordService,
                "Password service is required"
        );

        this.timingGuard = Objects.requireNonNull(
                timingGuard,
                "Authentication timing guard is required"
        );

        this.transactionService = Objects.requireNonNull(
                transactionService,
                "Authentication transaction service is required"
        );
    }

    @Transactional(propagation = Propagation.NEVER)
    public AuthenticationResponse authenticate(
            LoginRequest request
    ) {

        if (request == null) {
            throw new InvalidCredentialsException();
        }

        String email = normalizeEmail(request.email());

        String password = request.password();

        if (password == null || password.isBlank()) {
            throw new InvalidCredentialsException();
        }

        Optional<User> candidate =
                userRepository.findByEmail(email);

        if (candidate.isEmpty()) {

            timingGuard.consumeVerificationTime(password);

            throw new InvalidCredentialsException();
        }

        User user = candidate.get();

        if (!user.canAuthenticate()) {

            timingGuard.consumeVerificationTime(password);

            throw new InvalidCredentialsException();
        }

        String verifiedPasswordHash =
                user.getPasswordHash();

        if (!passwordService.matches(
                password,
                verifiedPasswordHash
        )) {

            throw new InvalidCredentialsException();
        }

        return transactionService.completeAuthentication(
                user.getId(),
                verifiedPasswordHash
        );
    }

    private static String normalizeEmail(String email) {

        if (email == null || email.isBlank()
                || email.length() > 254) {

            throw new InvalidCredentialsException();
        }

        String normalized = email.trim()
                .toLowerCase(Locale.ROOT);

        if (normalized.length() > 254
                || !EMAIL_PATTERN.matcher(normalized).matches()) {

            throw new InvalidCredentialsException();
        }

        return normalized;
    }
}
