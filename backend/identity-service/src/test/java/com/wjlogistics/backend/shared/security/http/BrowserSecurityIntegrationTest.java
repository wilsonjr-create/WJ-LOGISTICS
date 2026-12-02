package com.wjlogistics.backend.shared.security.http;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "wjlogistics.security.cors.allowed-origins=https://localhost:5173"
})
@AutoConfigureMockMvc
@Testcontainers
class BrowserSecurityIntegrationTest
        extends RsaIntegrationTestSupport {

    private static final String LOGIN = "/api/v1/auth/login";
    private static final String CSRF = "/api/v1/auth/csrf";
    private static final String ORIGIN = "https://localhost:5173";
    private static final String COOKIE_NAME = "__Host-wj_csrf";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldIssueSecureCsrfTokenWithoutSession() throws Exception {

        mockMvc.perform(get(CSRF))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE, containsString(COOKIE_NAME + "=")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE, containsString("; Secure")))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE, containsString("; HttpOnly")))
                .andExpect(result -> {

                    Cookie csrfCookie = result.getResponse()
                            .getCookie(COOKIE_NAME);

                    assertNotNull(csrfCookie);

                    assertEquals(
                            "Lax",
                            csrfCookie.getAttribute("SameSite"),
                            "CSRF cookie must preserve SameSite=Lax"
                    );

                    assertNull(csrfCookie.getDomain());
                    assertEquals("/", csrfCookie.getPath());
                    assertTrue(csrfCookie.getSecure());
                    assertTrue(csrfCookie.isHttpOnly());
                })
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE, containsString("; Path=/")))
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)));
    }

    @Test
    void shouldRejectLoginWithoutCsrfToken() throws Exception {

        mockMvc.perform(post(LOGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(cookie().doesNotExist("__Secure-wj_refresh"))
                .andExpect(result -> {

                    var response = result.getResponse();

                    assertTrue(
                            response.getHeaders(HttpHeaders.SET_COOKIE)
                                    .stream()
                                    .noneMatch(value -> value.startsWith(
                                            "__Secure-wj_refresh="
                                    )),
                            "Rejected login must not issue a refresh token"
                    );

                    assertFalse(
                            response.getContentAsString()
                                    .contains("accessToken")
                    );

                    assertNull(result.getHandler());
                    assertNull(result.getRequest().getSession(false));

                    for (Cookie issuedCookie : response.getCookies()) {

                        assertEquals(
                                COOKIE_NAME,
                                issuedCookie.getName(),
                                "Only CSRF cookie issuance is permitted"
                        );

                        assertTrue(issuedCookie.getSecure());
                        assertTrue(issuedCookie.isHttpOnly());
                        assertEquals("/", issuedCookie.getPath());
                        assertEquals(
                                "Lax",
                                issuedCookie.getAttribute("SameSite")
                        );
                        assertNull(issuedCookie.getDomain());
                    }
                });
    }

    @Test
    void shouldAcceptMatchingCsrfCookieAndHeader() throws Exception {

        var result = mockMvc.perform(get(CSRF))
                .andExpect(status().isOk())
                .andReturn();

        Cookie cookie = result.getResponse().getCookie(COOKIE_NAME);

        assertNotNull(cookie);

        String token = JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.token"
        );

        assertNotNull(token);

        mockMvc.perform(post(LOGIN)
                        .cookie(cookie)
                        .header("X-XSRF-TOKEN", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(response -> assertNull(
                        response.getRequest().getSession(false)));
    }

    @Test
    void shouldRejectMismatchedCsrfToken() throws Exception {

        mockMvc.perform(post(LOGIN)
                        .cookie(new Cookie(COOKIE_NAME, "different-token"))
                        .header("X-XSRF-TOKEN", "invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void shouldAllowTrustedCorsPreflight() throws Exception {

        mockMvc.perform(options(LOGIN)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                                "Content-Type, X-XSRF-TOKEN"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void shouldRejectUntrustedCorsPreflight() throws Exception {

        mockMvc.perform(options(LOGIN)
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void shouldRejectUntrustedOriginOnActualRequest() throws Exception {

        mockMvc.perform(get(CSRF)
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void shouldAllowTrustedOriginToObtainCsrfToken() throws Exception {

        mockMvc.perform(get(CSRF)
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }
}
