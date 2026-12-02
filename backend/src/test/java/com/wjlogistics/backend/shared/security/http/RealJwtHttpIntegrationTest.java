package com.wjlogistics.backend.shared.security.http;

import com.wjlogistics.backend.identity.application.security.PasswordService;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.shared.security.jwt.JwtTokenService;
import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RealJwtHttpIntegrationTest
        extends RsaIntegrationTestSupport {

    private static final String LOGIN_PATH =
            "/api/v1/auth/login";

    private static final String SYSTEM_PATH =
            "/api/v1/system/info";

    private static final String PASSWORD =
            "Http-integration-password-2026";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName(
                "wjlogistics_real_jwt_http_test"
        );

        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String email;

    @BeforeEach
    void setUp() {
        email = "http-auth-"
                + UUID.randomUUID()
                + "@example.com";
    }

    @AfterEach
    void cleanUp() {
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

    @Test
    void shouldAuthenticateAndAccessProtectedEndpoint()
            throws Exception {

        User user = createActiveUser();

        String token = login();

        Jwt decoded = jwtDecoder.decode(token);

        assertEquals(
                user.getId().toString(),
                decoded.getSubject()
        );

        assertEquals(
                "ADMIN",
                decoded.getClaimAsString("role")
        );

        assertEquals(
                "access",
                decoded.getClaimAsString("token_use")
        );

        mockMvc.perform(
                        get(SYSTEM_PATH)
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + token
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application")
                        .value("WJ LOGISTICS"))
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)
                ));

        User persisted = userRepository
                .findById(user.getId())
                .orElseThrow();

        assertNotNull(persisted.getLastLoginAt());

        assertEquals(
                user.getPasswordHash(),
                persisted.getPasswordHash()
        );
    }

    @Test
    void shouldAllowRealJwtOnHealthEndpoint()
            throws Exception {

        createActiveUser();

        String token = login();

        mockMvc.perform(
                        get("/actuator/health")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + token
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("UP"));
    }

    @Test
    void shouldRejectIncorrectPassword()
            throws Exception {

        User user = createActiveUser();

        assertInvalidCredentials(
                "Incorrect-password-2026"
        );

        assertNull(userRepository
                .findById(user.getId())
                .orElseThrow()
                .getLastLoginAt());
    }

    @Test
    void shouldRejectUnknownUser()
            throws Exception {

        assertInvalidCredentials(PASSWORD);

        assertFalse(
                userRepository.existsByEmail(email)
        );
    }

    @Test
    void shouldRejectSuspendedUser()
            throws Exception {

        User user = createActiveUser();

        user.suspend();

        userRepository.save(user);

        assertInvalidCredentials(PASSWORD);

        assertNull(userRepository
                .findById(user.getId())
                .orElseThrow()
                .getLastLoginAt());
    }

    @Test
    void shouldRejectInactiveUser()
            throws Exception {

        User user = createActiveUser();

        user.deactivate();

        userRepository.save(user);

        assertInvalidCredentials(PASSWORD);

        assertNull(userRepository
                .findById(user.getId())
                .orElseThrow()
                .getLastLoginAt());
    }

    @Test
    void shouldRejectPendingVerificationUser()
            throws Exception {

        User user = new User(
                "HTTP Test Administrator",
                email,
                passwordService.hash(PASSWORD),
                UserRole.ADMIN
        );

        userRepository.save(user);

        assertInvalidCredentials(PASSWORD);

        assertNull(userRepository
                .findById(user.getId())
                .orElseThrow()
                .getLastLoginAt());
    }

    @Test
    void shouldRejectTamperedSignature()
            throws Exception {

        createActiveUser();

        String token = login();

        String[] parts = token.split("\\.");

        assertEquals(3, parts.length);

        String signature = parts[2];

        char replacement =
                signature.charAt(0) == 'A' ? 'B' : 'A';

        String tampered = parts[0]
                + "."
                + parts[1]
                + "."
                + replacement
                + signature.substring(1);

        assertNotEquals(token, tampered);

        mockMvc.perform(
                        get(SYSTEM_PATH)
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tampered
                                )
                )
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        HttpHeaders.WWW_AUTHENTICATE,
                        startsWith("Bearer")
                ));
    }

    @Test
    void shouldDenyFleetAccessEvenWithValidAdminToken()
            throws Exception {

        createActiveUser();

        String token = login();

        mockMvc.perform(
                        get("/api/v1/vehicles")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + token
                                )
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldNotCreateAuthenticatedHttpSession()
            throws Exception {

        createActiveUser();

        String token = login();

        mockMvc.perform(
                        get(SYSTEM_PATH)
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + token
                                )
                )
                .andExpect(status().isOk())
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)
                ));

        mockMvc.perform(get(SYSTEM_PATH))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldIssueUniqueTokensForRepeatedLogins()
            throws Exception {

        createActiveUser();

        String first = login();
        String second = login();

        assertNotEquals(first, second);

        Jwt firstJwt = jwtDecoder.decode(first);
        Jwt secondJwt = jwtDecoder.decode(second);

        assertNotNull(firstJwt.getId());
        assertNotNull(secondJwt.getId());

        assertNotEquals(
                firstJwt.getId(),
                secondJwt.getId()
        );

        assertEquals(
                firstJwt.getSubject(),
                secondJwt.getSubject()
        );
    }

    private User createActiveUser() {

        User user = new User(
                "HTTP Test Administrator",
                email,
                passwordService.hash(PASSWORD),
                UserRole.ADMIN
        );

        user.activate();

        return userRepository.save(user);
    }

    private String login() throws Exception {

        Instant beforeLogin = Instant.now();

        var loginResult = mockMvc.perform(
                        post(LOGIN_PATH).with(csrf().asHeader())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(loginBody(PASSWORD))
                )
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA,
                        "no-cache"
                ))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("__Secure-wj_refresh=")
                ))
                .andExpect(jsonPath("$.tokenType")
                        .value("Bearer"))
                .andExpect(jsonPath("$.expiresIn")
                        .value(
                                jwtTokenService.getAccessTokenExpiresIn()
                        ))
                .andExpect(jsonPath("$.email")
                        .value(email))
                .andExpect(jsonPath("$.accessToken")
                        .isString())
                .andExpect(jsonPath("$.refreshToken")
                        .doesNotExist())
                .andExpect(jsonPath("$.tokenHash")
                        .doesNotExist())
                .andExpect(jsonPath("$.passwordHash")
                        .doesNotExist())
                .andExpect(jsonPath("$.password")
                        .doesNotExist())
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)
                ))
                .andReturn();

        String response = loginResult.getResponse()
                .getContentAsString();

        String cookie = loginResult.getResponse()
                .getHeader(HttpHeaders.SET_COOKIE);

        assertNotNull(cookie);

        String prefix = "__Secure-wj_refresh=";

        assertTrue(cookie.startsWith(prefix));

        int separator = cookie.indexOf(';');

        assertTrue(separator > prefix.length());

        String rawRefreshToken = cookie.substring(
                prefix.length(),
                separator
        );

        assertEquals(43, rawRefreshToken.length());

        assertTrue(cookie.contains("; Path=/api/v1/auth"));
        var maxAgeMatcher = java.util.regex.Pattern
                .compile("(?:^|;\\s*)Max-Age=(\\d+)(?:;|$)")
                .matcher(cookie);

        assertTrue(maxAgeMatcher.find());

        long maxAge = Long.parseLong(maxAgeMatcher.group(1));

        assertTrue(maxAge > 0);
        assertTrue(maxAge <= Duration.ofDays(7).getSeconds());
        assertFalse(cookie.contains("; Domain="));
        assertTrue(cookie.contains("; Secure"));
        assertTrue(cookie.contains("; HttpOnly"));
        assertTrue(cookie.contains("; SameSite=Lax"));

        assertFalse(response.contains(rawRefreshToken));
        assertFalse(response.contains(PASSWORD));
        assertFalse(response.contains("\"refreshToken\""));
        assertFalse(response.contains("\"tokenHash\""));

        String expectedHash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(
                        rawRefreshToken.getBytes(
                                StandardCharsets.US_ASCII
                        )
                )
        );

        var persistedHashes = jdbcTemplate.queryForList(
                "SELECT rt.token_hash "
                        + "FROM refresh_tokens rt "
                        + "JOIN refresh_token_families rtf "
                        + "ON rtf.id = rt.family_id "
                        + "JOIN users u ON u.id = rtf.user_id "
                        + "WHERE u.email = ?",
                String.class,
                email
        );

        assertTrue(
                persistedHashes.contains(expectedHash),
                "Refresh token hash must be persisted in PostgreSQL"
        );

        var expiration = jdbcTemplate.queryForObject(
                "SELECT LEAST(rt.expires_at, rtf.expires_at) "
                        + "FROM refresh_tokens rt "
                        + "JOIN refresh_token_families rtf "
                        + "ON rtf.id = rt.family_id "
                        + "WHERE rt.token_hash = ?",
                java.time.OffsetDateTime.class,
                expectedHash
        );

        assertNotNull(expiration);

        long maximumRemaining = Duration.between(
                beforeLogin,
                expiration.toInstant()
        ).getSeconds();

        long minimumRemaining = Duration.between(
                Instant.now(),
                expiration.toInstant()
        ).getSeconds();

        assertTrue(maxAge <= maximumRemaining);
        assertTrue(maxAge >= minimumRemaining);

        assertFalse(response.contains(expectedHash));

        String token = JsonPath.read(
                response,
                "$.accessToken"
        );

        assertNotNull(token);
        assertFalse(token.isBlank());

        return token;
    }

    private void assertInvalidCredentials(
            String password
    ) throws Exception {

        mockMvc.perform(
                        post(LOGIN_PATH).with(csrf().asHeader())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(loginBody(password))
                )
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.code")
                        .value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.detail")
                        .value("Invalid email or password"))
                .andExpect(jsonPath("$.accessToken")
                        .doesNotExist())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA,
                        "no-cache"
                ))
                .andExpect(content().string(
                        not(containsString(password))
                ))
                .andExpect(content().string(
                        not(containsString(email))
                ));
    }

    private String loginBody(String password) {

        return """
                {
                    "email": "%s",
                    "password": "%s"
                }
                """.formatted(email, password);
    }
}
