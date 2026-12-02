package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.dto.LoginRequest;
import com.wjlogistics.backend.identity.application.dto.AuthenticationResponse;
import com.wjlogistics.backend.identity.application.exception.InvalidCredentialsException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthenticationServiceTest {

    private static final String EMAIL =
            "test@example.com";

    private static final String PASSWORD =
            "Test-password-2026";

    private static final String PASSWORD_HASH =
            "test-password-hash";

    private UserRepository userRepository;

    private PasswordService passwordService;

    private AuthenticationTimingGuard timingGuard;

    private AuthenticationTransactionService transactionService;

    private AuthenticationService service;

    private User user;

    @BeforeEach
    void setUp() {

        userRepository = mock(UserRepository.class);

        passwordService = mock(PasswordService.class);

        timingGuard = mock(AuthenticationTimingGuard.class);

        transactionService =
                mock(AuthenticationTransactionService.class);

        service = new AuthenticationService(
                userRepository,
                passwordService,
                timingGuard,
                transactionService
        );

        user = new User(
                "Test User",
                EMAIL,
                PASSWORD_HASH,
                UserRole.ADMIN
        );

        user.activate();
    }

    private void assertRejected(LoginRequest request) {

        var exception = assertThrows(
                InvalidCredentialsException.class,
                () -> service.authenticate(request)
        );

        assertEquals(
                "Invalid email or password",
                exception.getMessage()
        );

        verifyNoInteractions(transactionService);
    }

    private AuthenticationResult prepareSuccess() {

        AuthenticationResponse response = new AuthenticationResponse(
                "test-access-token",
                "Bearer",
                900L,
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole()
        );

        AuthenticationResult result = new AuthenticationResult(
                response,
                new IssuedRefreshToken(
                        new RefreshTokenGenerator().generate().rawToken(),
                        java.time.Instant.now().plus(
                                java.time.Duration.ofDays(7)
                        )
                )
        );

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(user));

        when(passwordService.matches(PASSWORD, PASSWORD_HASH))
                .thenReturn(true);

        when(transactionService.completeAuthentication(
                user.getId(),
                PASSWORD_HASH
        )).thenReturn(result);

        return result;
    }

    @Test
    void shouldRejectMissingRepository() {

        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationService(
                        null,
                        passwordService,
                        timingGuard,
                        transactionService
                )
        );
    }

    @Test
    void shouldRejectMissingPasswordService() {

        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationService(
                        userRepository,
                        null,
                        timingGuard,
                        transactionService
                )
        );
    }

    @Test
    void shouldRejectMissingTimingGuard() {

        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationService(
                        userRepository,
                        passwordService,
                        null,
                        transactionService
                )
        );
    }

    @Test
    void shouldRejectMissingTransactionService() {

        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationService(
                        userRepository,
                        passwordService,
                        timingGuard,
                        null
                )
        );
    }

    @Test
    void shouldRejectMissingRequest() {

        assertRejected(null);

        verifyNoInteractions(
                userRepository,
                passwordService,
                timingGuard
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "   ",
            "invalid",
            "test@",
            "@example.com",
            "test@example",
            "test user@example.com",
            "test@@example.com"
    })
    void shouldRejectInvalidEmail(String email) {

        assertRejected(
                new LoginRequest(email, PASSWORD)
        );

        verifyNoInteractions(
                userRepository,
                passwordService,
                timingGuard
        );
    }

    @Test
    void shouldRejectOversizedEmail() {

        assertRejected(
                new LoginRequest(
                        "a".repeat(255) + "@example.com",
                        PASSWORD
                )
        );

        verifyNoInteractions(
                userRepository,
                passwordService,
                timingGuard
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void shouldRejectMissingPassword(String password) {

        assertRejected(
                new LoginRequest(EMAIL, password)
        );

        verifyNoInteractions(
                userRepository,
                passwordService,
                timingGuard
        );
    }

    @Test
    void shouldRejectUnknownUser() {

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.empty());

        assertRejected(
                new LoginRequest(EMAIL, PASSWORD)
        );

        verify(timingGuard)
                .consumeVerificationTime(PASSWORD);

        verifyNoInteractions(passwordService);
    }

    @Test
    void shouldRejectSuspendedUser() {

        user.suspend();

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(user));

        assertRejected(
                new LoginRequest(EMAIL, PASSWORD)
        );

        verify(timingGuard)
                .consumeVerificationTime(PASSWORD);

        verifyNoInteractions(passwordService);
    }

    @Test
    void shouldRejectInactiveUser() {

        user.deactivate();

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(user));

        assertRejected(
                new LoginRequest(EMAIL, PASSWORD)
        );

        verify(timingGuard)
                .consumeVerificationTime(PASSWORD);

        verifyNoInteractions(passwordService);
    }

    @Test
    void shouldRejectPendingVerificationUser() {

        User pendingUser = new User(
                "Pending User",
                EMAIL,
                PASSWORD_HASH,
                UserRole.VIEWER
        );

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(pendingUser));

        assertRejected(
                new LoginRequest(EMAIL, PASSWORD)
        );

        verify(timingGuard)
                .consumeVerificationTime(PASSWORD);

        verifyNoInteractions(passwordService);
    }

    @Test
    void shouldRejectIncorrectPassword() {

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(user));

        when(passwordService.matches(PASSWORD, PASSWORD_HASH))
                .thenReturn(false);

        assertRejected(
                new LoginRequest(EMAIL, PASSWORD)
        );

        verify(passwordService)
                .matches(PASSWORD, PASSWORD_HASH);

        verifyNoInteractions(timingGuard);
    }

    @Test
    void shouldAuthenticateActiveUser() {

        var expected = prepareSuccess();

        var actual = service.authenticate(
                new LoginRequest(EMAIL, PASSWORD)
        );

        assertSame(expected, actual);

        verifyNoInteractions(timingGuard);
    }

    @Test
    void shouldNormalizeEmailBeforeLookup() {

        var expected = prepareSuccess();

        var actual = service.authenticate(
                new LoginRequest(
                        "  TEST@EXAMPLE.COM  ",
                        PASSWORD
                )
        );

        assertSame(expected, actual);

        verify(userRepository)
                .findByEmail(EMAIL);
    }

    @Test
    void shouldPreservePasswordWhitespace() {

        String password = "  Test-password-2026  ";

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(user));

        when(passwordService.matches(password, PASSWORD_HASH))
                .thenReturn(false);

        assertRejected(
                new LoginRequest(EMAIL, password)
        );

        verify(passwordService)
                .matches(password, PASSWORD_HASH);
    }

    @Test
    void shouldVerifyPasswordBeforeCompletingAuthentication() {

        prepareSuccess();

        service.authenticate(
                new LoginRequest(EMAIL, PASSWORD)
        );

        var order = inOrder(
                userRepository,
                passwordService,
                transactionService
        );

        order.verify(userRepository)
                .findByEmail(EMAIL);

        order.verify(passwordService)
                .matches(PASSWORD, PASSWORD_HASH);

        order.verify(transactionService)
                .completeAuthentication(
                        user.getId(),
                        PASSWORD_HASH
                );

        order.verifyNoMoreInteractions();
    }

    @Test
    void shouldPassOriginallyVerifiedHashToTransactionService() {

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(user));

        when(passwordService.matches(PASSWORD, PASSWORD_HASH))
                .thenAnswer(invocation -> {

                    user.changePasswordHash("changed-hash");

                    return true;
                });

        when(transactionService.completeAuthentication(
                user.getId(),
                PASSWORD_HASH
        )).thenThrow(new InvalidCredentialsException());

        assertThrows(
                InvalidCredentialsException.class,
                () -> service.authenticate(
                        new LoginRequest(EMAIL, PASSWORD)
                )
        );

        verify(transactionService)
                .completeAuthentication(
                        user.getId(),
                        PASSWORD_HASH
                );
    }

    @Test
    void shouldPropagateRepositoryFailure() {

        when(userRepository.findByEmail(EMAIL))
                .thenThrow(
                        new IllegalStateException(
                                "Database unavailable"
                        )
                );

        assertThrows(
                IllegalStateException.class,
                () -> service.authenticate(
                        new LoginRequest(EMAIL, PASSWORD)
                )
        );

        verifyNoInteractions(
                passwordService,
                timingGuard,
                transactionService
        );
    }

    @Test
    void shouldPropagateTransactionFailure() {

        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(user));

        when(passwordService.matches(PASSWORD, PASSWORD_HASH))
                .thenReturn(true);

        when(transactionService.completeAuthentication(
                user.getId(),
                PASSWORD_HASH
        )).thenThrow(
                new IllegalStateException(
                        "Transaction failure"
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> service.authenticate(
                        new LoginRequest(EMAIL, PASSWORD)
                )
        );
    }
}
