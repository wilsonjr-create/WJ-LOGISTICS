package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.dto.LoginRequest;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncodingException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@Testcontainers
class AuthenticationRollbackIntegrationTest
        extends RsaIntegrationTestSupport {

    private static final String PASSWORD =
            "Rollback-password-2026";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_auth_rollback_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private JwtEncoder jwtEncoder;

    @MockitoSpyBean
    private RefreshTokenIssuanceService refreshTokenIssuanceService;

    private String email;

    @BeforeEach
    void setUp() {

        email = "rollback-" + UUID.randomUUID() + "@example.com";
    }

    @AfterEach
    void cleanup() {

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
                "Rollback Test User",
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

    private void simulateSigningFailure() {

        doThrow(
                new JwtEncodingException(
                        "Simulated signing failure"
                )
        ).when(jwtEncoder).encode(any());
    }

    private void assertAuthenticationFails() {

        assertThrows(
                JwtEncodingException.class,
                () -> authenticationService.authenticate(
                        new LoginRequest(email, PASSWORD)
                )
        );
    }

    @Test
    void shouldRollbackFirstLoginWhenTokenGenerationFails() {

        User user = createActiveUser();

        User before = reload(user);

        assertNull(before.getLastLoginAt());

        simulateSigningFailure();

        assertAuthenticationFails();

        User after = reload(user);

        assertNull(after.getLastLoginAt());

        assertEquals(
                before.getUpdatedAt(),
                after.getUpdatedAt()
        );

        verify(jwtEncoder).encode(any());
    }

    @Test
    void shouldPreservePreviousLoginWhenTokenGenerationFails() {

        User user = createActiveUser();

        authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        User before = reload(user);

        assertNotNull(before.getLastLoginAt());

        simulateSigningFailure();

        assertAuthenticationFails();

        User after = reload(user);

        assertEquals(
                before.getLastLoginAt(),
                after.getLastLoginAt()
        );

        assertEquals(
                before.getUpdatedAt(),
                after.getUpdatedAt()
        );
    }

    @Test
    void shouldPreserveAccountDataAfterRollback() {

        User user = createActiveUser();

        User before = reload(user);

        simulateSigningFailure();

        assertAuthenticationFails();

        User after = reload(user);

        assertAll(
                () -> assertEquals(before.getId(), after.getId()),
                () -> assertEquals(before.getFullName(), after.getFullName()),
                () -> assertEquals(before.getEmail(), after.getEmail()),
                () -> assertEquals(before.getPasswordHash(), after.getPasswordHash()),
                () -> assertEquals(before.getRole(), after.getRole()),
                () -> assertEquals(before.getStatus(), after.getStatus()),
                () -> assertEquals(before.getCreatedAt(), after.getCreatedAt()),
                () -> assertEquals(before.getUpdatedAt(), after.getUpdatedAt()),
                () -> assertEquals(before.getLastLoginAt(), after.getLastLoginAt())
        );
    }

    @Test
    void shouldRollbackDatabaseUpdateAfterActualFlush() {

        User user = createActiveUser();

        User before = reload(user);

        doAnswer(invocation -> {

            assertTrue(
                    TransactionSynchronizationManager
                            .isActualTransactionActive()
            );

            Boolean loginRecorded = jdbcTemplate.queryForObject(
                    "SELECT last_login_at IS NOT NULL FROM users WHERE id = ?",
                    Boolean.class,
                    user.getId()
            );

            assertEquals(Boolean.TRUE, loginRecorded);

            throw new JwtEncodingException(
                    "Simulated failure after database flush"
            );

        }).when(jwtEncoder).encode(any());

        assertAuthenticationFails();

        User after = reload(user);

        assertNull(after.getLastLoginAt());

        assertEquals(
                before.getUpdatedAt(),
                after.getUpdatedAt()
        );

        assertFalse(
                TransactionSynchronizationManager
                        .isActualTransactionActive()
        );
    }

    @Test
    void shouldAllowSuccessfulRetryAfterRollback() {

        User user = createActiveUser();

        doThrow(
                new JwtEncodingException(
                        "Temporary signing failure"
                )
        ).doCallRealMethod()
                .when(jwtEncoder).encode(any());

        assertAuthenticationFails();

        assertNull(reload(user).getLastLoginAt());

        var response = authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        assertNotNull(response.accessToken());

        assertFalse(response.accessToken().isBlank());

        assertEquals(user.getId(), response.userId());

        assertNotNull(reload(user).getLastLoginAt());

        verify(jwtEncoder, times(2)).encode(any());
    }

    private long countRefreshTokenFamilies(User user) {

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token_families WHERE user_id = ?",
                Long.class,
                user.getId()
        );

        assertNotNull(count);

        return count;
    }

    private long countRefreshTokens(User user) {

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_tokens rt "
                        + "JOIN refresh_token_families rtf "
                        + "ON rtf.id = rt.family_id "
                        + "WHERE rtf.user_id = ?",
                Long.class,
                user.getId()
        );

        assertNotNull(count);

        return count;
    }

    private void assertRefreshTokenCounts(
            User user,
            long expectedFamilies,
            long expectedTokens
    ) {

        assertEquals(
                expectedFamilies,
                countRefreshTokenFamilies(user)
        );

        assertEquals(
                expectedTokens,
                countRefreshTokens(user)
        );
    }

    private RefreshTokenIssuanceService issuanceSpy() {

        RefreshTokenIssuanceService target =
                AopTestUtils.getUltimateTargetObject(
                        refreshTokenIssuanceService
                );

        assertNotNull(target);

        assertTrue(
                mockingDetails(target).isSpy(),
                "Expected Mockito spy behind transactional proxy"
        );

        return target;
    }

    private void simulateFailureAfterRefreshTokenIssuance(
            User user,
            long previousFamilies,
            long previousTokens
    ) {

        doAnswer(invocation -> {

            assertTrue(
                    TransactionSynchronizationManager
                            .isActualTransactionActive()
            );

            IssuedRefreshToken issued =
                    (IssuedRefreshToken) invocation.callRealMethod();

            assertNotNull(issued);
            assertNotNull(issued.expiresAt());

            assertRefreshTokenCounts(
                    user,
                    previousFamilies + 1,
                    previousTokens + 1
            );

            Boolean loginRecorded = jdbcTemplate.queryForObject(
                    "SELECT last_login_at IS NOT NULL FROM users WHERE id = ?",
                    Boolean.class,
                    user.getId()
            );

            assertEquals(Boolean.TRUE, loginRecorded);

            throw new IllegalStateException(
                    "Simulated failure after refresh token issuance"
            );

        }).when(issuanceSpy()).issue(any(User.class));
    }

    private void assertRefreshTokenIssuanceFails() {

        var exception = assertThrows(
                IllegalStateException.class,
                () -> authenticationService.authenticate(
                        new LoginRequest(email, PASSWORD)
                )
        );

        assertEquals(
                "Simulated failure after refresh token issuance",
                exception.getMessage()
        );

        assertFalse(
                TransactionSynchronizationManager
                        .isActualTransactionActive()
        );
    }

    @Test
    void shouldRollbackRefreshTokenIssuanceAfterFlush() {

        User user = createActiveUser();

        User before = reload(user);

        assertNull(before.getLastLoginAt());

        assertRefreshTokenCounts(user, 0, 0);

        simulateFailureAfterRefreshTokenIssuance(
                user,
                0,
                0
        );

        assertRefreshTokenIssuanceFails();

        User after = reload(user);

        assertNull(after.getLastLoginAt());

        assertEquals(
                before.getUpdatedAt(),
                after.getUpdatedAt()
        );

        assertRefreshTokenCounts(user, 0, 0);

        verify(issuanceSpy())
                .issue(any(User.class));
    }

    @Test
    void shouldPreservePreviousRefreshTokensAfterIssuanceRollback() {

        User user = createActiveUser();

        authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        User before = reload(user);

        assertNotNull(before.getLastLoginAt());

        assertRefreshTokenCounts(user, 1, 1);

        var previousFamilies = jdbcTemplate.queryForList(
                "SELECT * FROM refresh_token_families "
                        + "WHERE user_id = ? ORDER BY id",
                user.getId()
        );

        var previousTokens = jdbcTemplate.queryForList(
                "SELECT rt.* FROM refresh_tokens rt "
                        + "JOIN refresh_token_families rtf "
                        + "ON rtf.id = rt.family_id "
                        + "WHERE rtf.user_id = ? ORDER BY rt.id",
                user.getId()
        );

        simulateFailureAfterRefreshTokenIssuance(
                user,
                1,
                1
        );

        assertRefreshTokenIssuanceFails();

        User after = reload(user);

        assertEquals(
                before.getLastLoginAt(),
                after.getLastLoginAt()
        );

        assertEquals(
                before.getUpdatedAt(),
                after.getUpdatedAt()
        );

        assertRefreshTokenCounts(user, 1, 1);

        assertTrue(previousFamilies.equals(
                jdbcTemplate.queryForList(
                        "SELECT * FROM refresh_token_families "
                                + "WHERE user_id = ? ORDER BY id",
                        user.getId()
                )
        ), "Previous refresh token family must remain unchanged");

        assertTrue(previousTokens.equals(
                jdbcTemplate.queryForList(
                        "SELECT rt.* FROM refresh_tokens rt "
                                + "JOIN refresh_token_families rtf "
                                + "ON rtf.id = rt.family_id "
                                + "WHERE rtf.user_id = ? ORDER BY rt.id",
                        user.getId()
                )
        ), "Previous refresh token must remain unchanged");
    }

    @Test
    void shouldAllowSuccessfulLoginAfterRefreshTokenIssuanceRollback() {

        User user = createActiveUser();

        simulateFailureAfterRefreshTokenIssuance(
                user,
                0,
                0
        );

        assertRefreshTokenIssuanceFails();

        assertRefreshTokenCounts(user, 0, 0);

        assertNull(reload(user).getLastLoginAt());

        doCallRealMethod()
                .when(issuanceSpy())
                .issue(any(User.class));

        var result = authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        assertNotNull(result.accessToken());
        assertFalse(result.accessToken().isBlank());

        assertNotNull(result.refreshToken());
        assertEquals(43, result.refreshToken().rawToken().length());

        assertNotNull(result.refreshToken().expiresAt());

        assertEquals(user.getId(), result.userId());

        assertNotNull(reload(user).getLastLoginAt());

        assertRefreshTokenCounts(user, 1, 1);

        verify(issuanceSpy(), times(2))
                .issue(any(User.class));
    }
}
