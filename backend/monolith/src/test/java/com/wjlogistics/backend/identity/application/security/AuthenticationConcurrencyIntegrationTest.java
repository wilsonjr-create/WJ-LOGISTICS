package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.dto.LoginRequest;
import com.wjlogistics.backend.identity.application.exception.InvalidCredentialsException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.UserStatus;
import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.NonNull;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@Testcontainers
class AuthenticationConcurrencyIntegrationTest
        extends RsaIntegrationTestSupport {

    private static final String PASSWORD =
            "Concurrent-password-2026";

    private static final String NEW_PASSWORD =
            "Updated-password-2026";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_auth_concurrency_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private PasswordService passwordService;

    private ExecutorService executor;

    private CountDownLatch passwordVerified;

    private CountDownLatch continueAuthentication;

    private String email;

    @BeforeEach
    void setUp() {

        email = "concurrency-" + UUID.randomUUID() + "@example.com";

        executor = Executors.newFixedThreadPool(2);

        passwordVerified = new CountDownLatch(1);

        continueAuthentication = new CountDownLatch(1);
    }

    @AfterEach
    void cleanup() throws InterruptedException {

        continueAuthentication.countDown();

        executor.shutdownNow();

        assertTrue(
                executor.awaitTermination(15, TimeUnit.SECONDS)
        );

        jdbcTemplate.update(
                "DELETE FROM refresh_tokens WHERE family_id IN ("
                        + "SELECT id FROM refresh_token_families "
                        + "WHERE user_id = "
                        + "(SELECT id FROM users WHERE email = ?))",
                email
        );

        jdbcTemplate.update(
                "DELETE FROM refresh_token_families "
                        + "WHERE user_id = "
                        + "(SELECT id FROM users WHERE email = ?)",
                email
        );

        jdbcTemplate.update(
                "DELETE FROM users WHERE email = ?",
                email
        );
    }

    private User createActiveUser() {

        User user = new User(
                "Concurrency Test User",
                email,
                passwordService.hash(PASSWORD),
                UserRole.ADMIN
        );

        user.activate();

        return userRepository.save(user);
    }

    private User reload(User user) {

        return userRepository.findById(user.getId())
                .orElseThrow();
    }

    private void updateAccount(
            UUID userId,
            Consumer<@NonNull User> operation
    ) {

        var transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(10);

        transaction.executeWithoutResult(status -> {

            User current = userRepository
                    .findByIdForUpdate(userId)
                    .orElseThrow();

            operation.accept(current);

            userRepository.save(current);
        });
    }

    private Future<AuthenticationResult>
            pauseAfterPasswordVerification(User user)
            throws InterruptedException {

        doAnswer(invocation -> {

            assertFalse(
                    TransactionSynchronizationManager
                            .isActualTransactionActive()
            );

            boolean matched =
                    (Boolean) invocation.callRealMethod();

            assertTrue(matched);

            passwordVerified.countDown();

            assertTrue(
                    continueAuthentication.await(
                            15,
                            TimeUnit.SECONDS
                    ),
                    "Authentication was not released"
            );

            return matched;

        }).when(passwordService).matches(
                eq(PASSWORD),
                eq(user.getPasswordHash())
        );

        Future<AuthenticationResult> future =
                executor.submit(() ->
                        authenticationService.authenticate(
                                new LoginRequest(email, PASSWORD)
                        )
                );

        assertTrue(
                passwordVerified.await(15, TimeUnit.SECONDS),
                "Password verification did not complete"
        );

        return future;
    }

    private void assertRejected(
            Future<AuthenticationResult> future
    ) {

        continueAuthentication.countDown();

        var exception = assertThrows(
                ExecutionException.class,
                () -> future.get(15, TimeUnit.SECONDS)
        );

        assertInstanceOf(
                InvalidCredentialsException.class,
                exception.getCause()
        );

        assertEquals(
                "Invalid email or password",
                exception.getCause().getMessage()
        );
    }

    @Test
    void shouldRejectPasswordChangedDuringAuthentication()
            throws Exception {

        User user = createActiveUser();

        String newHash =
                passwordService.hash(NEW_PASSWORD);

        var future =
                pauseAfterPasswordVerification(user);

        updateAccount(
                user.getId(),
                current -> current.changePasswordHash(newHash)
        );

        assertRejected(future);

        User restored = reload(user);

        assertEquals(newHash, restored.getPasswordHash());

        assertNull(restored.getLastLoginAt());

        assertEquals(
                UserStatus.ACTIVE,
                restored.getStatus()
        );
    }

    @Test
    void shouldRejectSuspensionDuringAuthentication()
            throws Exception {

        User user = createActiveUser();

        var future =
                pauseAfterPasswordVerification(user);

        updateAccount(
                user.getId(),
                account -> account.suspend()
        );

        assertRejected(future);

        User restored = reload(user);

        assertEquals(
                UserStatus.SUSPENDED,
                restored.getStatus()
        );

        assertNull(restored.getLastLoginAt());
    }

    @Test
    void shouldRejectDeactivationDuringAuthentication()
            throws Exception {

        User user = createActiveUser();

        var future =
                pauseAfterPasswordVerification(user);

        updateAccount(
                user.getId(),
                account -> account.deactivate()
        );

        assertRejected(future);

        User restored = reload(user);

        assertEquals(
                UserStatus.INACTIVE,
                restored.getStatus()
        );

        assertNull(restored.getLastLoginAt());
    }

    @Test
    void shouldUseUpdatedRoleDuringAuthentication()
            throws Exception {

        User user = createActiveUser();

        var future =
                pauseAfterPasswordVerification(user);

        updateAccount(
                user.getId(),
                current -> current.changeRole(UserRole.VIEWER)
        );

        continueAuthentication.countDown();

        var response =
                future.get(15, TimeUnit.SECONDS);

        var jwt =
                jwtDecoder.decode(response.accessToken());

        assertEquals(
                UserRole.VIEWER,
                response.role()
        );

        assertEquals(
                "VIEWER",
                jwt.getClaimAsString("role")
        );

        assertEquals(
                UserRole.VIEWER,
                reload(user).getRole()
        );

        assertNotNull(
                reload(user).getLastLoginAt()
        );
    }

    @Test
    void shouldUseUpdatedNameDuringAuthentication()
            throws Exception {

        User user = createActiveUser();

        var future =
                pauseAfterPasswordVerification(user);

        updateAccount(
                user.getId(),
                current -> current.changeFullName(
                        "Updated Concurrency User"
                )
        );

        continueAuthentication.countDown();

        var response =
                future.get(15, TimeUnit.SECONDS);

        assertEquals(
                "Updated Concurrency User",
                response.fullName()
        );

        assertEquals(
                "Updated Concurrency User",
                reload(user).getFullName()
        );

        assertNotNull(
                reload(user).getLastLoginAt()
        );
    }

    @Test
    void shouldSupportConcurrentSuccessfulLogins()
            throws Exception {

        User user = createActiveUser();

        CountDownLatch start = new CountDownLatch(1);

        var first = executor.submit(() -> {

            assertTrue(start.await(15, TimeUnit.SECONDS));

            return authenticationService.authenticate(
                    new LoginRequest(email, PASSWORD)
            );
        });

        var second = executor.submit(() -> {

            assertTrue(start.await(15, TimeUnit.SECONDS));

            return authenticationService.authenticate(
                    new LoginRequest(email, PASSWORD)
            );
        });

        start.countDown();

        var firstResponse =
                first.get(20, TimeUnit.SECONDS);

        var secondResponse =
                second.get(20, TimeUnit.SECONDS);

        var firstJwt =
                jwtDecoder.decode(firstResponse.accessToken());

        var secondJwt =
                jwtDecoder.decode(secondResponse.accessToken());

        assertEquals(
                user.getId().toString(),
                firstJwt.getSubject()
        );

        assertEquals(
                user.getId().toString(),
                secondJwt.getSubject()
        );

        assertNotEquals(
                firstJwt.getId(),
                secondJwt.getId()
        );

        User restored = reload(user);

        assertNotNull(restored.getLastLoginAt());

        assertEquals(
                restored.getLastLoginAt(),
                restored.getUpdatedAt()
        );

        assertEquals(
                user.getPasswordHash(),
                restored.getPasswordHash()
        );

        assertEquals(
                UserStatus.ACTIVE,
                restored.getStatus()
        );
    }
}
