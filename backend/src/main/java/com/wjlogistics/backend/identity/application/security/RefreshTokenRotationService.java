package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.exception.InvalidRefreshTokenException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
public class RefreshTokenRotationService {

    private final RefreshTokenGenerator generator;

    private final RefreshTokenRotationTransactionService transactionService;

    public RefreshTokenRotationService(
            RefreshTokenGenerator generator,
            RefreshTokenRotationTransactionService transactionService
    ) {
        this.generator = Objects.requireNonNull(generator);
        this.transactionService = Objects.requireNonNull(transactionService);
    }

    /**
     * Rejects invalid credentials outside the mutation transaction.
     * A reuse-related revocation must commit before this method
     * throws an authentication exception.
     */
    @Transactional(propagation = Propagation.NEVER)
    public AuthenticationResult rotate(String rawToken) {

        if (rawToken == null || rawToken.length() != 43) {
            throw new InvalidRefreshTokenException();
        }

        String tokenHash;

        try {
            tokenHash = generator.hash(rawToken);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRefreshTokenException();
        }

        return transactionService.rotate(tokenHash)
                .orElseThrow(InvalidRefreshTokenException::new);
    }
}
