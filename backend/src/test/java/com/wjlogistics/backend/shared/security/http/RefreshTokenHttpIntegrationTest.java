package com.wjlogistics.backend.shared.security.http;

import com.jayway.jsonpath.JsonPath;

import com.wjlogistics.backend.identity.application.dto.LoginRequest;
import com.wjlogistics.backend.identity.application.security.AuthenticationService;
import com.wjlogistics.backend.identity.application.security.PasswordService;
import com.wjlogistics.backend.identity.application.security.RefreshTokenGenerator;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamilyRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRevocationReason;
import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "wjlogistics.security.cors.allowed-origins=https://localhost:5173"
})
@AutoConfigureMockMvc
@Testcontainers
class RefreshTokenHttpIntegrationTest
        extends RsaIntegrationTestSupport {

    private static final String REFRESH = "/api/v1/auth/refresh";

    private static final String CSRF = "/api/v1/auth/csrf";

    private static final String REFRESH_COOKIE = "__Secure-wj_refresh";

    private static final String CSRF_COOKIE = "__Host-wj_csrf";

    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    private static final String ORIGIN = "https://localhost:5173";

    private static final String PASSWORD = "Refresh-http-password-2026";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthenticationService authentication;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenGenerator generator;

    @Autowired
    private RefreshTokenRepository tokens;

    @Autowired
    private RefreshTokenFamilyRepository families;

    @Autowired
    private JwtDecoder jwtDecoder;

    private User user;

    @BeforeEach
    void setUp() {

        user = new User(
                "HTTP Refresh User",
                "refresh-http-" + UUID.randomUUID() + "@example.com",
                passwordService.hash(PASSWORD),
                UserRole.ADMIN
        );

        user.activate();

        user = users.save(user);
    }

    private String login() {

        return authentication.authenticate(
                new LoginRequest(user.getEmail(), PASSWORD)
        ).refreshToken().rawToken();
    }

    private RefreshToken stored(String rawToken) {

        return tokens.findByTokenHash(
                generator.hash(rawToken)
        ).orElseThrow();
    }

    private record CsrfCredentials(
            Cookie cookie,
            String token
    ) {

        @Override
        public String toString() {
            return "CsrfCredentials[REDACTED]";
        }
    }

    private CsrfCredentials obtainCsrf() throws Exception {

        var result = mockMvc.perform(
                        get(CSRF)
                                .secure(true)
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value(CSRF_HEADER))
                .andReturn();

        Cookie cookie = result.getResponse().getCookie(CSRF_COOKIE);

        assertNotNull(cookie);

        String token = JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.token"
        );

        assertNotNull(token);

        return new CsrfCredentials(cookie, token);
    }

    private MockHttpServletRequestBuilder refreshRequest(
            CsrfCredentials csrf,
            Cookie... refreshCookies
    ) {

        var request = post(REFRESH)
                .secure(true)
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .cookie(csrf.cookie())
                .header(CSRF_HEADER, csrf.token());

        if (refreshCookies.length > 0) {
            request.cookie(refreshCookies);
        }

        return request;
    }

    private void assertInvalidRefresh(
            ResultActions result
    ) throws Exception {

        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(
                        "INVALID_REFRESH_TOKEN"))
                .andExpect(jsonPath("$.detail").value(
                        "Invalid refresh token"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA, "no-cache"))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString(REFRESH_COOKIE + "=;")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("Max-Age=0")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; Secure")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; HttpOnly")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; SameSite=Lax")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; Path=/api/v1/auth")));
    }

    private String extractNewRefreshToken(
            String header
    ) {

        assertNotNull(header);

        assertTrue(header.startsWith(REFRESH_COOKIE + "="));

        int end = header.indexOf(';');

        assertTrue(end > REFRESH_COOKIE.length() + 1);

        String rawToken = header.substring(
                REFRESH_COOKIE.length() + 1,
                end
        );

        assertEquals(43, rawToken.length());

        return rawToken;
    }

    @Test
    void shouldRotateRefreshCookieAndIssueValidAccessToken()
            throws Exception {

        String original = login();

        var before = stored(original);

        var csrf = obtainCsrf();

        var response = mockMvc.perform(
                        refreshRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.userId").value(
                        user.getId().toString()))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.tokenHash").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA, "no-cache"))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; Secure")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; HttpOnly")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; SameSite=Lax")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; Path=/api/v1/auth")))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        ORIGIN))
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)))
                .andReturn()
                .getResponse();

        String cookie = response.getHeader(HttpHeaders.SET_COOKIE);

        assertNotNull(cookie);

        assertFalse(cookie.contains("; Domain="));

        String replacement = extractNewRefreshToken(cookie);

        String body = response.getContentAsString();

        String accessToken = JsonPath.read(body, "$.accessToken");

        assertNotNull(accessToken);

        var decoded = jwtDecoder.decode(accessToken);

        assertEquals(
                user.getId().toString(),
                decoded.getSubject()
        );

        assertEquals(
                "access",
                decoded.getClaimAsString("token_use")
        );

        assertFalse(body.contains(original));
        assertFalse(body.contains(replacement));

        assertNotEquals(original, replacement);

        assertTrue(stored(original).isConsumed());

        var persisted = stored(replacement);

        assertFalse(persisted.isConsumed());

        assertEquals(
                before.getFamilyId(),
                persisted.getFamilyId()
        );

        assertEquals(
                before.getExpiresAt(),
                persisted.getExpiresAt()
        );

        assertFalse(body.contains(persisted.getTokenHash()));

        assertEquals(
                2,
                tokens.findByFamilyId(before.getFamilyId()).size()
        );
    }

    @Test
    void shouldCommitReuseRevocationBeforeReturningUnauthorized()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        var response = mockMvc.perform(
                        refreshRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();

        String replacement = extractNewRefreshToken(
                response.getHeader(HttpHeaders.SET_COOKIE)
        );

        assertInvalidRefresh(
                mockMvc.perform(
                        refreshRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
        );

        var family = families.findById(
                stored(original).getFamilyId()
        ).orElseThrow();

        assertTrue(family.isRevoked());

        assertEquals(
                RefreshTokenRevocationReason.TOKEN_REUSE,
                family.getRevocationReason()
        );

        assertInvalidRefresh(
                mockMvc.perform(
                        refreshRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, replacement)
                        )
                )
        );
    }

    @Test
    void shouldRejectMissingRefreshCookie() throws Exception {

        assertInvalidRefresh(
                mockMvc.perform(
                        refreshRequest(obtainCsrf())
                )
        );
    }

    @Test
    void shouldRejectMalformedRefreshCookie() throws Exception {

        assertInvalidRefresh(
                mockMvc.perform(
                        refreshRequest(
                                obtainCsrf(),
                                new Cookie(REFRESH_COOKIE, "invalid")
                        )
                )
        );
    }

    @Test
    void shouldRejectUnknownRefreshCookie() throws Exception {

        String unknown = generator.generate().rawToken();

        assertInvalidRefresh(
                mockMvc.perform(
                        refreshRequest(
                                obtainCsrf(),
                                new Cookie(REFRESH_COOKIE, unknown)
                        )
                )
        );

        assertTrue(families.findByUserId(user.getId()).isEmpty());
    }

    @Test
    void shouldRejectDuplicateRefreshCookiesWithoutConsumption()
            throws Exception {

        String original = login();

        assertInvalidRefresh(
                mockMvc.perform(
                        refreshRequest(
                                obtainCsrf(),
                                new Cookie(REFRESH_COOKIE, original),
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
        );

        assertFalse(stored(original).isConsumed());
    }

    @Test
    void shouldRejectMissingCsrfWithoutConsumingRefreshToken()
            throws Exception {

        String original = login();

        mockMvc.perform(
                        post(REFRESH)
                                .secure(true)
                                .cookie(new Cookie(
                                        REFRESH_COOKIE,
                                        original
                                ))
                )
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(REFRESH_COOKIE));

        assertFalse(stored(original).isConsumed());
    }

    @Test
    void shouldRejectInvalidCsrfWithoutConsumingRefreshToken()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        mockMvc.perform(
                        post(REFRESH)
                                .secure(true)
                                .cookie(
                                        csrf.cookie(),
                                        new Cookie(
                                                REFRESH_COOKIE,
                                                original
                                        )
                                )
                                .header(CSRF_HEADER, "invalid-token")
                )
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(REFRESH_COOKIE));

        assertFalse(stored(original).isConsumed());
    }

    @Test
    void shouldRejectUntrustedOriginWithoutConsumingRefreshToken()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        mockMvc.perform(
                        post(REFRESH)
                                .secure(true)
                                .header(
                                        HttpHeaders.ORIGIN,
                                        "https://untrusted.example"
                                )
                                .cookie(
                                        csrf.cookie(),
                                        new Cookie(
                                                REFRESH_COOKIE,
                                                original
                                        )
                                )
                                .header(CSRF_HEADER, csrf.token())
                )
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(REFRESH_COOKIE))
                .andExpect(header().doesNotExist(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        assertFalse(stored(original).isConsumed());
    }

    private MockHttpServletRequestBuilder logoutRequest(
            CsrfCredentials csrf,
            Cookie... refreshCookies
    ) {

        var request = post("/api/v1/auth/logout")
                .secure(true)
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .cookie(csrf.cookie())
                .header(CSRF_HEADER, csrf.token());

        if (refreshCookies.length > 0) {
            request.cookie(refreshCookies);
        }

        return request;
    }

    private void assertSuccessfulLogout(
            ResultActions result
    ) throws Exception {

        result.andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA, "no-cache"))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString(REFRESH_COOKIE + "=;")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("Max-Age=0")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; Secure")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; HttpOnly")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; SameSite=Lax")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; Path=/api/v1/auth")))
                .andExpect(response -> assertNull(
                        response.getRequest().getSession(false)));
    }

    @Test
    void shouldRevokeFamilyOnLogout() throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        assertSuccessfulLogout(
                mockMvc.perform(
                        logoutRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
        );

        var family = families.findById(
                stored(original).getFamilyId()
        ).orElseThrow();

        assertTrue(family.isRevoked());

        assertEquals(
                RefreshTokenRevocationReason.LOGOUT,
                family.getRevocationReason()
        );

        assertInvalidRefresh(
                mockMvc.perform(
                        refreshRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
        );
    }

    @Test
    void shouldPreserveRevocationMetadataOnRepeatedLogout()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        var cookie = new Cookie(REFRESH_COOKIE, original);

        assertSuccessfulLogout(
                mockMvc.perform(logoutRequest(csrf, cookie))
        );

        var familyId = stored(original).getFamilyId();

        var before = families.findById(familyId).orElseThrow();

        assertSuccessfulLogout(
                mockMvc.perform(logoutRequest(csrf, cookie))
        );

        var after = families.findById(familyId).orElseThrow();

        assertEquals(before.getRevokedAt(), after.getRevokedAt());

        assertEquals(
                before.getRevocationReason(),
                after.getRevocationReason()
        );
    }

    @Test
    void shouldPreserveIndependentSessionOnLogout()
            throws Exception {

        String first = login();

        String independent = login();

        var csrf = obtainCsrf();

        assertSuccessfulLogout(
                mockMvc.perform(
                        logoutRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, first)
                        )
                )
        );

        assertFalse(
                families.findById(
                        stored(independent).getFamilyId()
                ).orElseThrow().isRevoked()
        );

        mockMvc.perform(
                        refreshRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, independent)
                        )
                )
                .andExpect(status().isOk());
    }

    @Test
    void shouldLogoutUsingConsumedTokenFromActiveFamily()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        var response = mockMvc.perform(
                        refreshRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();

        String replacement = extractNewRefreshToken(
                response.getHeader(HttpHeaders.SET_COOKIE)
        );

        assertTrue(stored(original).isConsumed());

        assertSuccessfulLogout(
                mockMvc.perform(
                        logoutRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
        );

        var family = families.findById(
                stored(replacement).getFamilyId()
        ).orElseThrow();

        assertEquals(
                RefreshTokenRevocationReason.LOGOUT,
                family.getRevocationReason()
        );

        assertInvalidRefresh(
                mockMvc.perform(
                        refreshRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, replacement)
                        )
                )
        );
    }

    @Test
    void shouldPreserveReuseRevocationOnLogout()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        var cookie = new Cookie(REFRESH_COOKIE, original);

        mockMvc.perform(refreshRequest(csrf, cookie))
                .andExpect(status().isOk());

        assertInvalidRefresh(
                mockMvc.perform(refreshRequest(csrf, cookie))
        );

        var familyId = stored(original).getFamilyId();

        var before = families.findById(familyId).orElseThrow();

        assertSuccessfulLogout(
                mockMvc.perform(logoutRequest(csrf, cookie))
        );

        var after = families.findById(familyId).orElseThrow();

        assertEquals(before.getRevokedAt(), after.getRevokedAt());

        assertEquals(
                RefreshTokenRevocationReason.TOKEN_REUSE,
                after.getRevocationReason()
        );
    }

    @Test
    void shouldLogoutWithoutValidRefreshCookie()
            throws Exception {

        var csrf = obtainCsrf();

        assertSuccessfulLogout(
                mockMvc.perform(logoutRequest(csrf))
        );

        assertSuccessfulLogout(
                mockMvc.perform(
                        logoutRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, "invalid")
                        )
                )
        );

        assertSuccessfulLogout(
                mockMvc.perform(
                        logoutRequest(
                                csrf,
                                new Cookie(
                                        REFRESH_COOKIE,
                                        generator.generate().rawToken()
                                )
                        )
                )
        );

        assertTrue(families.findByUserId(user.getId()).isEmpty());
    }

    @Test
    void shouldNotRevokeFamilyWithAmbiguousLogoutCookies()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        assertSuccessfulLogout(
                mockMvc.perform(
                        logoutRequest(
                                csrf,
                                new Cookie(REFRESH_COOKIE, original),
                                new Cookie(REFRESH_COOKIE, original)
                        )
                )
        );

        assertFalse(
                families.findById(
                        stored(original).getFamilyId()
                ).orElseThrow().isRevoked()
        );
    }

    @Test
    void shouldRejectLogoutWithoutCsrf()
            throws Exception {

        String original = login();

        mockMvc.perform(
                        post("/api/v1/auth/logout")
                                .secure(true)
                                .cookie(new Cookie(
                                        REFRESH_COOKIE,
                                        original
                                ))
                )
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(REFRESH_COOKIE));

        assertFalse(
                families.findById(
                        stored(original).getFamilyId()
                ).orElseThrow().isRevoked()
        );
    }

    @Test
    void shouldRejectLogoutWithInvalidCsrf()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        mockMvc.perform(
                        post("/api/v1/auth/logout")
                                .secure(true)
                                .cookie(
                                        csrf.cookie(),
                                        new Cookie(REFRESH_COOKIE, original)
                                )
                                .header(CSRF_HEADER, "invalid-token")
                )
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(REFRESH_COOKIE));

        assertFalse(
                families.findById(
                        stored(original).getFamilyId()
                ).orElseThrow().isRevoked()
        );
    }

    @Test
    void shouldRejectLogoutFromUntrustedOrigin()
            throws Exception {

        String original = login();

        var csrf = obtainCsrf();

        mockMvc.perform(
                        post("/api/v1/auth/logout")
                                .secure(true)
                                .header(
                                        HttpHeaders.ORIGIN,
                                        "https://untrusted.example"
                                )
                                .cookie(
                                        csrf.cookie(),
                                        new Cookie(REFRESH_COOKIE, original)
                                )
                                .header(CSRF_HEADER, csrf.token())
                )
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(REFRESH_COOKIE));

        assertFalse(
                families.findById(
                        stored(original).getFamilyId()
                ).orElseThrow().isRevoked()
        );
    }

}
