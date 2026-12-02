package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.dto.LoginRequest;
import com.wjlogistics.backend.identity.application.exception.InvalidRefreshTokenException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamily;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamilyRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRevocationReason;
import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncodingException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@Testcontainers
class RefreshTokenRotationIntegrationTest
        extends RsaIntegrationTestSupport {

    private static final String PASSWORD = "Rotation-password-2026";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private AuthenticationService authentication;

    @Autowired
    private RefreshTokenRotationService rotation;

    @Autowired
    private RefreshTokenLogoutService logoutService;

    @Autowired
    private RefreshTokenGenerator generator;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenRepository tokens;

    @Autowired
    private RefreshTokenFamilyRepository families;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private JwtEncoder jwtEncoder;

    private User user;

    @BeforeEach
    void setUp() {

        user = new User(
                "Rotation Integration User",
                "rotation-" + UUID.randomUUID() + "@example.com",
                passwordService.hash(PASSWORD),
                UserRole.ADMIN
        );

        user.activate();

        user = users.save(user);
    }

    private AuthenticationResult login() {

        return authentication.authenticate(
                new LoginRequest(user.getEmail(), PASSWORD)
        );
    }

    private RefreshToken stored(String rawToken) {

        return tokens.findByTokenHash(
                generator.hash(rawToken)
        ).orElseThrow();
    }

    private RefreshTokenFamily family(RefreshToken token) {

        return families.findById(
                token.getFamilyId()
        ).orElseThrow();
    }

    private TransactionTemplate tx() {

        var template = new TransactionTemplate(transactionManager);

        template.setTimeout(15);

        return template;
    }

    private void assertRejected(String rawToken) {

        assertThrows(
                InvalidRefreshTokenException.class,
                () -> rotation.rotate(rawToken)
        );
    }

    @Test
    void shouldRotateTokenWithinOriginalFamily() {

        var initial = login();
        var original = stored(initial.refreshToken().rawToken());

        var result = rotation.rotate(
                initial.refreshToken().rawToken()
        );

        var replacement = stored(result.refreshToken().rawToken());

        assertNotEquals(
                initial.refreshToken().rawToken(),
                result.refreshToken().rawToken()
        );

        assertNotEquals(initial.accessToken(), result.accessToken());
        assertEquals(user.getId(), result.userId());
        assertEquals(original.getFamilyId(), replacement.getFamilyId());
        assertTrue(stored(initial.refreshToken().rawToken()).isConsumed());
        assertFalse(replacement.isConsumed());
        assertFalse(family(replacement).isRevoked());
        assertEquals(2, tokens.findByFamilyId(original.getFamilyId()).size());
        assertEquals(1, families.findByUserId(user.getId()).size());
    }

    @Test
    void shouldPreserveAbsoluteExpiration() {

        var initial = login();

        var first = rotation.rotate(
                initial.refreshToken().rawToken()
        );

        var second = rotation.rotate(
                first.refreshToken().rawToken()
        );

        assertEquals(
                initial.refreshToken().expiresAt(),
                first.refreshToken().expiresAt()
        );

        assertEquals(
                initial.refreshToken().expiresAt(),
                second.refreshToken().expiresAt()
        );

        var current = stored(second.refreshToken().rawToken());

        assertEquals(
                initial.refreshToken().expiresAt(),
                current.getExpiresAt()
        );

        assertEquals(
                3,
                tokens.findByFamilyId(current.getFamilyId()).size()
        );
    }

    @Test
    void shouldCommitFamilyRevocationOnTokenReuse() {

        var initial = login();

        var replacement = rotation.rotate(
                initial.refreshToken().rawToken()
        );

        assertRejected(initial.refreshToken().rawToken());

        var persistedFamily = family(
                stored(replacement.refreshToken().rawToken())
        );

        assertTrue(persistedFamily.isRevoked());

        assertEquals(
                RefreshTokenRevocationReason.TOKEN_REUSE,
                persistedFamily.getRevocationReason()
        );

        assertRejected(replacement.refreshToken().rawToken());
    }

    @Test
    void shouldNotRevokeIndependentLoginFamily() {

        var first = login();
        var independent = login();

        rotation.rotate(first.refreshToken().rawToken());

        assertRejected(first.refreshToken().rawToken());

        var result = rotation.rotate(
                independent.refreshToken().rawToken()
        );

        assertFalse(
                family(stored(result.refreshToken().rawToken())).isRevoked()
        );

        assertEquals(2, families.findByUserId(user.getId()).size());
    }

    @Test
    void shouldPreserveOriginalRevocationMetadata() {

        var initial = login();
        var original = stored(initial.refreshToken().rawToken());

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(user.getId()).orElseThrow();

            var locked = families.findByIdForUpdate(
                    original.getFamilyId()
            ).orElseThrow();

            locked.revoke(
                    RefreshTokenRevocationReason.LOGOUT,
                    Instant.now().truncatedTo(ChronoUnit.MICROS)
            );

            families.save(locked);
        });

        var before = family(original);

        assertRejected(initial.refreshToken().rawToken());

        var after = family(original);

        assertEquals(before.getRevokedAt(), after.getRevokedAt());

        assertEquals(
                RefreshTokenRevocationReason.LOGOUT,
                after.getRevocationReason()
        );

        assertFalse(stored(initial.refreshToken().rawToken()).isConsumed());
    }

    @Test
    void shouldRejectMissingMalformedAndUnknownTokens() {

        assertRejected(null);
        assertRejected("");
        assertRejected("invalid");
        assertRejected("!".repeat(43));
        assertRejected("A".repeat(1000));
        assertRejected(generator.generate().rawToken());

        assertTrue(families.findByUserId(user.getId()).isEmpty());
    }

    @Test
    void shouldRejectExpiredToken() {

        var generated = generator.generate();

        Instant start = Instant.now()
                .minusSeconds(7200)
                .truncatedTo(ChronoUnit.MICROS);

        var original = Objects.requireNonNull(
                tx().execute(status -> {

                    users.findByIdForUpdate(user.getId()).orElseThrow();

                    var family = families.save(
                            new RefreshTokenFamily(
                                    user.getId(),
                                    start,
                                    start.plusSeconds(14400)
                            )
                    );

                    return tokens.save(new RefreshToken(
                            family.getId(),
                            generated.tokenHash(),
                            start,
                            start.plusSeconds(3600)
                    ));
                })
        );

        assertRejected(generated.rawToken());

        assertFalse(stored(generated.rawToken()).isConsumed());
        assertFalse(family(original).isRevoked());
        assertEquals(1, tokens.findByFamilyId(original.getFamilyId()).size());
    }

    @Test
    void shouldRejectExpiredFamily() {

        var generated = generator.generate();

        Instant start = Instant.now()
                .minusSeconds(7200)
                .truncatedTo(ChronoUnit.MICROS);

        var original = Objects.requireNonNull(
                tx().execute(status -> {

                    users.findByIdForUpdate(user.getId()).orElseThrow();

                    var family = families.save(
                            new RefreshTokenFamily(
                                    user.getId(),
                                    start,
                                    start.plusSeconds(3600)
                            )
                    );

                    return tokens.save(new RefreshToken(
                            family.getId(),
                            generated.tokenHash(),
                            start,
                            start.plusSeconds(14400)
                    ));
                })
        );

        assertRejected(generated.rawToken());

        assertFalse(stored(generated.rawToken()).isConsumed());
        assertEquals(1, tokens.findByFamilyId(original.getFamilyId()).size());
    }

    @Test
    void shouldRevokeFamilyWhenAccountIsDisabled() {

        var initial = login();

        tx().executeWithoutResult(status -> {

            var locked = users.findByIdForUpdate(
                    user.getId()
            ).orElseThrow();

            locked.suspend();

            users.save(locked);
        });

        assertRejected(initial.refreshToken().rawToken());

        var original = stored(initial.refreshToken().rawToken());

        assertFalse(original.isConsumed());

        assertEquals(
                RefreshTokenRevocationReason.ACCOUNT_DISABLED,
                family(original).getRevocationReason()
        );
    }

    @Test
    void shouldRollbackRotationWhenJwtSigningFails() {

        var initial = login();

        var original = stored(initial.refreshToken().rawToken());

        doThrow(new JwtEncodingException("Simulated rotation failure"))
                .when(jwtEncoder).encode(any());

        assertThrows(
                JwtEncodingException.class,
                () -> rotation.rotate(initial.refreshToken().rawToken())
        );

        assertFalse(stored(initial.refreshToken().rawToken()).isConsumed());
        assertFalse(family(original).isRevoked());

        assertEquals(
                1,
                tokens.findByFamilyId(original.getFamilyId()).size()
        );

        doCallRealMethod().when(jwtEncoder).encode(any());

        var retry = rotation.rotate(
                initial.refreshToken().rawToken()
        );

        assertNotNull(retry.refreshToken());

        assertTrue(
                stored(initial.refreshToken().rawToken()).isConsumed()
        );

        assertEquals(
                2,
                tokens.findByFamilyId(original.getFamilyId()).size()
        );
    }

    @Test
    void shouldRejectRotationInsideExternalTransaction() {

        var initial = login();

        assertThrows(
                IllegalTransactionStateException.class,
                () -> tx().executeWithoutResult(status ->
                        rotation.rotate(initial.refreshToken().rawToken()))
        );

        assertFalse(stored(initial.refreshToken().rawToken()).isConsumed());
    }

    @Test
    void shouldRevokeFamilyOnConcurrentReuse() throws Exception {

        var initial = login();
        var original = stored(initial.refreshToken().rawToken());

        String rawToken = initial.refreshToken().rawToken();

        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);

        var executor = Executors.newFixedThreadPool(2);

        try {

            java.util.concurrent.Callable<Boolean> request = () -> {

                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start timeout");
                }

                try {
                    rotation.rotate(rawToken);
                    return true;
                } catch (InvalidRefreshTokenException exception) {
                    return false;
                }
            };

            var first = executor.submit(request);
            var second = executor.submit(request);

            assertTrue(ready.await(10, TimeUnit.SECONDS));

            start.countDown();

            boolean firstSucceeded = first.get(30, TimeUnit.SECONDS);
            boolean secondSucceeded = second.get(30, TimeUnit.SECONDS);

            assertNotEquals(firstSucceeded, secondSucceeded);

            assertEquals(
                    RefreshTokenRevocationReason.TOKEN_REUSE,
                    family(original).getRevocationReason()
            );

            assertTrue(stored(rawToken).isConsumed());

            var history = tokens.findByFamilyId(original.getFamilyId());

            assertEquals(2, history.size());

            assertEquals(
                    1L,
                    history.stream()
                            .filter(token -> !token.isConsumed())
                            .count()
            );

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(20, TimeUnit.SECONDS)
            );
        }
    }

    @Test
    void shouldRollbackLogoutOnTransactionFailure() {

        var initial = login();

        String rawToken = initial.refreshToken().rawToken();

        var original = stored(rawToken);

        var before = family(original);

        assertFalse(before.isRevoked());

        assertThrows(
                IllegalStateException.class,
                () -> tx().executeWithoutResult(status -> {

                    logoutService.logout(rawToken);

                    var revoked = family(original);

                    assertTrue(revoked.isRevoked());

                    assertEquals(
                            RefreshTokenRevocationReason.LOGOUT,
                            revoked.getRevocationReason()
                    );

                    throw new IllegalStateException(
                            "Simulated failure after logout revocation"
                    );
                })
        );

        var after = family(original);

        assertFalse(after.isRevoked());
        assertNull(after.getRevokedAt());
        assertNull(after.getRevocationReason());

        assertFalse(stored(rawToken).isConsumed());

        var renewed = rotation.rotate(rawToken);

        assertNotNull(renewed.refreshToken());

        assertTrue(stored(rawToken).isConsumed());

        assertFalse(
                family(stored(renewed.refreshToken().rawToken()))
                        .isRevoked()
        );
    }

    @Test
    void shouldSerializeConcurrentLogoutAndRefresh()
            throws Exception {

        var initial = login();

        String rawToken = initial.refreshToken().rawToken();

        var original = stored(rawToken);

        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);

        var executor = Executors.newFixedThreadPool(2);

        try {

            var refreshFuture = executor.submit(() -> {

                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Refresh start timeout"
                    );
                }

                try {

                    return java.util.Optional.of(
                            rotation.rotate(rawToken)
                    );

                } catch (InvalidRefreshTokenException exception) {

                    return java.util.Optional
                            .<AuthenticationResult>empty();
                }
            });

            var logoutFuture = executor.submit(() -> {

                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Logout start timeout"
                    );
                }

                logoutService.logout(rawToken);

                return Boolean.TRUE;
            });

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS)
            );

            start.countDown();

            var refreshResult = refreshFuture.get(
                    30,
                    TimeUnit.SECONDS
            );

            assertEquals(
                    Boolean.TRUE,
                    logoutFuture.get(30, TimeUnit.SECONDS)
            );

            var persistedFamily = family(original);

            assertTrue(persistedFamily.isRevoked());

            assertEquals(
                    RefreshTokenRevocationReason.LOGOUT,
                    persistedFamily.getRevocationReason()
            );

            var history = tokens.findByFamilyId(
                    original.getFamilyId()
            );

            if (refreshResult.isPresent()) {

                var renewed = refreshResult.orElseThrow();

                assertEquals(2, history.size());

                assertTrue(stored(rawToken).isConsumed());

                assertRejected(
                        renewed.refreshToken().rawToken()
                );

            } else {

                assertEquals(1, history.size());

                assertFalse(stored(rawToken).isConsumed());
            }

            assertRejected(rawToken);

            var finalFamily = family(original);

            assertEquals(
                    persistedFamily.getRevokedAt(),
                    finalFamily.getRevokedAt()
            );

            assertEquals(
                    RefreshTokenRevocationReason.LOGOUT,
                    finalFamily.getRevocationReason()
            );

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            20,
                            TimeUnit.SECONDS
                    )
            );
        }
    }

}
