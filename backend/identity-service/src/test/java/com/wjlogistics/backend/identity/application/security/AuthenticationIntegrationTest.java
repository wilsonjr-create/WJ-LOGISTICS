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
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class AuthenticationIntegrationTest extends RsaIntegrationTestSupport {

    private static final String PASSWORD =
            "Integration-password-2026";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_authentication_test");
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
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private String email;

    @BeforeEach
    void setUp() {

        email = "auth-" + UUID.randomUUID() + "@example.com";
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

    private User createUser(UserStatus status, UserRole role) {

        User user = new User(
                "Integration User",
                email,
                passwordService.hash(PASSWORD),
                role
        );

        switch (status) {

            case ACTIVE -> user.activate();

            case SUSPENDED -> {
                user.activate();
                user.suspend();
            }

            case INACTIVE -> {
                user.activate();
                user.deactivate();
            }

            case PENDING_VERIFICATION -> {
                // Preserve initial account status.
            }
        }

        return userRepository.save(user);
    }

    private User reload(User user) {

        return userRepository.findById(user.getId())
                .orElseThrow();
    }

    private void assertRejected(String suppliedPassword) {

        var exception = assertThrows(
                InvalidCredentialsException.class,
                () -> authenticationService.authenticate(
                        new LoginRequest(email, suppliedPassword)
                )
        );

        assertEquals(
                "Invalid email or password",
                exception.getMessage()
        );
    }

    @Test
    void shouldAuthenticateWithRealBcryptAndRsaJwt() {

        User user = createUser(
                UserStatus.ACTIVE,
                UserRole.ADMIN
        );

        var response = authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        var jwt = jwtDecoder.decode(response.accessToken());

        assertAll(
                () -> assertEquals(user.getId(), response.userId()),
                () -> assertEquals(email, response.email()),
                () -> assertEquals("Bearer", response.tokenType()),
                () -> assertEquals(900L, response.expiresIn()),
                () -> assertEquals(UserRole.ADMIN, response.role()),
                () -> assertEquals(user.getId().toString(), jwt.getSubject()),
                () -> assertEquals("ADMIN", jwt.getClaimAsString("role")),
                () -> assertEquals("access", jwt.getClaimAsString("token_use"))
        );
    }

    @Test
    void shouldPersistLastLoginAfterSuccessfulAuthentication() {

        User user = createUser(
                UserStatus.ACTIVE,
                UserRole.MANAGER
        );

        assertNull(reload(user).getLastLoginAt());

        Instant before = Instant.now().minusSeconds(1);

        authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        User restored = reload(user);

        Instant lastLogin = restored.getLastLoginAt();

        assertNotNull(lastLogin);

        assertFalse(lastLogin.isBefore(before));

        assertFalse(
                lastLogin.isAfter(Instant.now().plusSeconds(1))
        );

        assertEquals(
                lastLogin,
                restored.getUpdatedAt()
        );

        assertEquals(
                user.getPasswordHash(),
                restored.getPasswordHash()
        );
    }

    @Test
    void shouldRejectIncorrectPasswordWithoutUpdatingAccount() {

        User user = createUser(
                UserStatus.ACTIVE,
                UserRole.ADMIN
        );

        User before = reload(user);

        assertRejected("Incorrect-password-2026");

        User after = reload(user);

        assertNull(after.getLastLoginAt());

        assertEquals(
                before.getUpdatedAt(),
                after.getUpdatedAt()
        );
    }

    @Test
    void shouldRejectUnknownUser() {

        assertTrue(
                userRepository.findByEmail(email).isEmpty()
        );

        assertRejected(PASSWORD);
    }

    @Test
    void shouldRejectSuspendedUser() {

        User user = createUser(
                UserStatus.SUSPENDED,
                UserRole.ADMIN
        );

        assertRejected(PASSWORD);

        assertNull(reload(user).getLastLoginAt());

        assertEquals(
                UserStatus.SUSPENDED,
                reload(user).getStatus()
        );
    }

    @Test
    void shouldRejectInactiveUser() {

        User user = createUser(
                UserStatus.INACTIVE,
                UserRole.MANAGER
        );

        assertRejected(PASSWORD);

        assertNull(reload(user).getLastLoginAt());
    }

    @Test
    void shouldRejectPendingVerificationUser() {

        User user = createUser(
                UserStatus.PENDING_VERIFICATION,
                UserRole.VIEWER
        );

        assertRejected(PASSWORD);

        assertNull(reload(user).getLastLoginAt());
    }

    @Test
    void shouldNormalizeEmailDuringAuthentication() {

        User user = createUser(
                UserStatus.ACTIVE,
                UserRole.DISPATCHER
        );

        var response = authenticationService.authenticate(
                new LoginRequest(
                        "  " + email.toUpperCase(
                                java.util.Locale.ROOT
                        ) + "  ",
                        PASSWORD
                )
        );

        assertEquals(user.getId(), response.userId());

        assertEquals(email, response.email());
    }

    @Test
    void shouldIssueUniqueTokensAcrossSuccessfulLogins() {

        createUser(
                UserStatus.ACTIVE,
                UserRole.DRIVER
        );

        var first = authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        var second = authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        var firstJwt = jwtDecoder.decode(first.accessToken());

        var secondJwt = jwtDecoder.decode(second.accessToken());

        assertNotNull(firstJwt.getId());

        assertNotNull(secondJwt.getId());

        assertNotEquals(firstJwt.getId(), secondJwt.getId());

        assertNotEquals(first.accessToken(), second.accessToken());
    }

    @Test
    void shouldRejectAuthenticationInsideExistingTransaction() {

        User user = createUser(
                UserStatus.ACTIVE,
                UserRole.ADMIN
        );

        var transaction =
                new TransactionTemplate(transactionManager);

        assertThrows(
                IllegalTransactionStateException.class,
                () -> transaction.executeWithoutResult(status ->
                        authenticationService.authenticate(
                                new LoginRequest(email, PASSWORD)
                        )
                )
        );

        assertNull(reload(user).getLastLoginAt());
    }

    @Test
    void shouldExcludeSensitiveInformationFromJwt() {

        createUser(
                UserStatus.ACTIVE,
                UserRole.ADMIN
        );

        var response = authenticationService.authenticate(
                new LoginRequest(email, PASSWORD)
        );

        var jwt = jwtDecoder.decode(response.accessToken());

        assertEquals(
                java.util.Set.of(
                        "iss", "sub", "aud",
                        "iat", "nbf", "exp",
                        "jti", "role", "token_use"
                ),
                jwt.getClaims().keySet()
        );
    }
}
