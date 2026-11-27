package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.dto.AuthenticationResponse;
import com.wjlogistics.backend.identity.application.exception.InvalidCredentialsException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.shared.security.jwt.JwtTokenService;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

@Service
public class AuthenticationTransactionService {

    private final UserRepository userRepository;

    private final JwtTokenService jwtTokenService;

    public AuthenticationTransactionService(
            UserRepository userRepository,
            JwtTokenService jwtTokenService
    ) {

        this.userRepository = Objects.requireNonNull(
                userRepository,
                "User repository is required"
        );

        this.jwtTokenService = Objects.requireNonNull(
                jwtTokenService,
                "JWT token service is required"
        );
    }

    @Transactional
    public AuthenticationResponse completeAuthentication(
            UUID userId,
            String verifiedPasswordHash
    ) {

        Objects.requireNonNull(
                userId,
                "User ID is required"
        );

        Objects.requireNonNull(
                verifiedPasswordHash,
                "Verified password hash is required"
        );

        User user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(InvalidCredentialsException::new);

        if (!user.canAuthenticate()) {
            throw new InvalidCredentialsException();
        }

        if (!verifiedPasswordHash.equals(
                user.getPasswordHash()
        )) {
            throw new InvalidCredentialsException();
        }

        user.recordLogin();

        User persistedUser = userRepository.save(user);

        Jwt accessToken =
                jwtTokenService.generateAccessToken(persistedUser);

        return new AuthenticationResponse(
                accessToken.getTokenValue(),
                "Bearer",
                jwtTokenService.getAccessTokenExpiresIn(),
                persistedUser.getId(),
                persistedUser.getFullName(),
                persistedUser.getEmail(),
                persistedUser.getRole()
        );
    }
}
