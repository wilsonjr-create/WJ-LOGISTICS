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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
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

        String response = mockMvc.perform(
                        post(LOGIN_PATH)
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
                .andExpect(jsonPath("$.tokenType")
                        .value("Bearer"))
                .andExpect(jsonPath("$.expiresIn")
                        .value(
                                jwtTokenService
                                        .getAccessTokenExpiresIn()
                        ))
                .andExpect(jsonPath("$.email")
                        .value(email))
                .andExpect(jsonPath("$.accessToken")
                        .isString())
                .andExpect(jsonPath("$.passwordHash")
                        .doesNotExist())
                .andExpect(jsonPath("$.password")
                        .doesNotExist())
                .andExpect(content().string(
                        not(containsString(PASSWORD))
                ))
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)
                ))
                .andReturn()
                .getResponse()
                .getContentAsString();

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
                        post(LOGIN_PATH)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(loginBody(password))
                )
                .andExpect(status().isUnauthorized())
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
