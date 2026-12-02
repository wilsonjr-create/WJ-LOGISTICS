package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.exception.InvalidCredentialsException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.shared.security.jwt.JwtTokenService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthenticationTransactionServiceTest {

    private static final String PASSWORD_HASH =
            "test-password-hash";

    private static final String TOKEN =
            "test-access-token";

    private UserRepository userRepository;

    private JwtTokenService jwtTokenService;

    private RefreshTokenIssuanceService refreshTokenIssuanceService;

    private AuthenticationTransactionService service;

    private User user;

    @BeforeEach
    void setUp() {

        userRepository = mock(UserRepository.class);

        jwtTokenService = mock(JwtTokenService.class);

        refreshTokenIssuanceService = mock(RefreshTokenIssuanceService.class);

        service = new AuthenticationTransactionService(
                userRepository,
                jwtTokenService,
                refreshTokenIssuanceService
        );

        user = new User(
                "Test User",
                "test@example.com",
                PASSWORD_HASH,
                UserRole.ADMIN
        );

        user.activate();
    }

    private void prepareSuccessfulAuthentication() {

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.of(user));

        when(userRepository.save(user))
                .thenReturn(user);

        Jwt jwt = mock(Jwt.class);

        when(jwt.getTokenValue()).thenReturn(TOKEN);

        when(jwtTokenService.generateAccessToken(user))
                .thenReturn(jwt);

        when(jwtTokenService.getAccessTokenExpiresIn())
                .thenReturn(900L);

        when(refreshTokenIssuanceService.issue(user))
                .thenReturn(new IssuedRefreshToken(
                        new RefreshTokenGenerator().generate().rawToken(),
                        Instant.now().plus(Duration.ofDays(7))
                ));
    }

    private void assertRejected() {

        var exception = assertThrows(
                InvalidCredentialsException.class,
                () -> service.completeAuthentication(
                        user.getId(),
                        PASSWORD_HASH
                )
        );

        assertEquals(
                "Invalid email or password",
                exception.getMessage()
        );

        verify(userRepository, never()).save(any());

        verifyNoInteractions(jwtTokenService, refreshTokenIssuanceService);

        assertNull(user.getLastLoginAt());
    }

    @Test
    void shouldRejectMissingRepository() {

        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationTransactionService(
                        null,
                        jwtTokenService,
                        refreshTokenIssuanceService
                )
        );
    }

    @Test
    void shouldRejectMissingJwtTokenService() {

        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationTransactionService(
                        userRepository,
                        null,
                        refreshTokenIssuanceService
                )
        );
    }

    @Test
    void shouldRejectMissingUserId() {

        assertThrows(
                NullPointerException.class,
                () -> service.completeAuthentication(
                        null,
                        PASSWORD_HASH
                )
        );

        verifyNoInteractions(
                userRepository,
                jwtTokenService,
                refreshTokenIssuanceService
        );
    }

    @Test
    void shouldRejectMissingVerifiedPasswordHash() {

        assertThrows(
                NullPointerException.class,
                () -> service.completeAuthentication(
                        user.getId(),
                        null
                )
        );

        verifyNoInteractions(
                userRepository,
                jwtTokenService,
                refreshTokenIssuanceService
        );
    }

    @Test
    void shouldRejectUserThatNoLongerExists() {

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.empty());

        assertRejected();
    }

    @Test
    void shouldRejectSuspendedUser() {

        user.suspend();

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.of(user));

        assertRejected();
    }

    @Test
    void shouldRejectInactiveUser() {

        user.deactivate();

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.of(user));

        assertRejected();
    }

    @Test
    void shouldRejectPendingVerificationUser() {

        user = new User(
                "Pending User",
                "pending@example.com",
                PASSWORD_HASH,
                UserRole.VIEWER
        );

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.of(user));

        assertRejected();
    }

    @Test
    void shouldRejectPasswordChangedDuringAuthentication() {

        user.changePasswordHash("changed-password-hash");

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.of(user));

        assertRejected();
    }

    @Test
    void shouldReturnCompleteAuthenticationResponse() {

        prepareSuccessfulAuthentication();

        var response = service.completeAuthentication(
                user.getId(),
                PASSWORD_HASH
        );

        assertAll(
                () -> assertEquals(TOKEN, response.accessToken()),
                () -> assertEquals("Bearer", response.tokenType()),
                () -> assertEquals(900L, response.expiresIn()),
                () -> assertEquals(user.getId(), response.userId()),
                () -> assertEquals(user.getFullName(), response.fullName()),
                () -> assertEquals(user.getEmail(), response.email()),
                () -> assertEquals(UserRole.ADMIN, response.role())
        );
    }

    @Test
    void shouldRecordLastLogin() {

        prepareSuccessfulAuthentication();

        assertNull(user.getLastLoginAt());

        service.completeAuthentication(
                user.getId(),
                PASSWORD_HASH
        );

        assertNotNull(user.getLastLoginAt());

        assertEquals(
                user.getLastLoginAt(),
                user.getUpdatedAt()
        );

        verify(userRepository).save(user);
    }

    @Test
    void shouldLockUserBeforePersistenceAndTokenGeneration() {

        prepareSuccessfulAuthentication();

        service.completeAuthentication(
                user.getId(),
                PASSWORD_HASH
        );

        var order = inOrder(
                userRepository,
                jwtTokenService,
                refreshTokenIssuanceService
        );

        order.verify(userRepository)
                .findByIdForUpdate(user.getId());

        order.verify(userRepository).save(user);

        order.verify(jwtTokenService)
                .generateAccessToken(user);

        order.verify(jwtTokenService)
                .getAccessTokenExpiresIn();

        order.verify(refreshTokenIssuanceService).issue(user);

        order.verifyNoMoreInteractions();
    }

    @Test
    void shouldUseCurrentUserRole() {

        user.changeRole(UserRole.VIEWER);

        prepareSuccessfulAuthentication();

        var response = service.completeAuthentication(
                user.getId(),
                PASSWORD_HASH
        );

        assertEquals(
                UserRole.VIEWER,
                response.role()
        );

        verify(jwtTokenService)
                .generateAccessToken(user);
    }

    @Test
    void shouldUsePersistedUserForTokenGeneration() {

        User persistedUser = User.restore(
                user.getId(),
                "Updated User",
                user.getEmail(),
                PASSWORD_HASH,
                UserRole.MANAGER,
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getLastLoginAt()
        );

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.of(user));

        when(userRepository.save(user))
                .thenReturn(persistedUser);

        Jwt jwt = mock(Jwt.class);

        when(jwt.getTokenValue()).thenReturn(TOKEN);

        when(jwtTokenService.generateAccessToken(persistedUser))
                .thenReturn(jwt);

        when(refreshTokenIssuanceService.issue(persistedUser))
                .thenReturn(new IssuedRefreshToken(
                        new RefreshTokenGenerator().generate().rawToken(),
                        Instant.now().plus(Duration.ofDays(7))
                ));

        when(jwtTokenService.getAccessTokenExpiresIn())
                .thenReturn(900L);



        var response = service.completeAuthentication(
                user.getId(),
                PASSWORD_HASH
        );

        assertEquals("Updated User", response.fullName());

        assertEquals(UserRole.MANAGER, response.role());

        verify(jwtTokenService)
                .generateAccessToken(persistedUser);
    }

    @Test
    void shouldNotGenerateTokenWhenPersistenceFails() {

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.of(user));

        when(userRepository.save(user))
                .thenThrow(
                        new IllegalStateException(
                                "Persistence failure"
                        )
                );

        assertThrows(
                IllegalStateException.class,
                () -> service.completeAuthentication(
                        user.getId(),
                        PASSWORD_HASH
                )
        );

        verifyNoInteractions(jwtTokenService, refreshTokenIssuanceService);
    }

    @Test
    void shouldPropagateTokenGenerationFailure() {

        when(userRepository.findByIdForUpdate(user.getId()))
                .thenReturn(Optional.of(user));

        when(userRepository.save(user))
                .thenReturn(user);

        when(jwtTokenService.generateAccessToken(user))
                .thenThrow(
                        new IllegalStateException(
                                "Token generation failure"
                        )
                );

        assertThrows(
                IllegalStateException.class,
                () -> service.completeAuthentication(
                        user.getId(),
                        PASSWORD_HASH
                )
        );

        verify(userRepository).save(user);

        verify(jwtTokenService, never())
                .getAccessTokenExpiresIn();
    }

    @Test
    void shouldNotAuthenticateDifferentUserId() {

        UUID unknownId = UUID.randomUUID();

        when(userRepository.findByIdForUpdate(unknownId))
                .thenReturn(Optional.empty());

        assertThrows(
                InvalidCredentialsException.class,
                () -> service.completeAuthentication(
                        unknownId,
                        PASSWORD_HASH
                )
        );

        verify(userRepository, never()).save(any());

        verifyNoInteractions(jwtTokenService, refreshTokenIssuanceService);
    }
}
