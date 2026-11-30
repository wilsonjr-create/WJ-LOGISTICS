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
}
