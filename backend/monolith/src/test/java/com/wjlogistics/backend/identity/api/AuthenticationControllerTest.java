package com.wjlogistics.backend.identity.api;

import com.wjlogistics.backend.identity.application.dto.LoginRequest;
import com.wjlogistics.backend.identity.application.dto.AuthenticationResponse;
import com.wjlogistics.backend.identity.application.exception.InvalidCredentialsException;
import com.wjlogistics.backend.identity.application.security.AuthenticationService;
import com.wjlogistics.backend.identity.application.security.AuthenticationResult;
import com.wjlogistics.backend.identity.application.security.IssuedRefreshToken;
import com.wjlogistics.backend.identity.application.security.RefreshTokenGenerator;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.shared.exception.GlobalExceptionHandler;
import com.wjlogistics.backend.shared.security.http.AuthenticationCacheControlFilter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;


import java.util.UUID;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthenticationControllerTest {

    private static final String LOGIN_PATH =
            "/api/v1/auth/login";

    private static final String EMAIL =
            "admin@example.com";

    private static final String PASSWORD =
            "Test-password-2026";

    private static final String TOKEN =
            "test-access-token";

    private static final String VALID_BODY = """
            {
                "email": "admin@example.com",
                "password": "Test-password-2026"
            }
            """;

    private AuthenticationService authenticationService;

    private MockMvc mockMvc;

    private RefreshTokenCookieFactory cookieFactory;

    @BeforeEach
    void setUp() {

        authenticationService =
                mock(AuthenticationService.class);

        cookieFactory = new RefreshTokenCookieFactory(
                Clock.fixed(
                        Instant.parse("2026-01-01T00:00:00Z"),
                        ZoneOffset.UTC
                )
        );

        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new AuthenticationController(
                                authenticationService,
                                cookieFactory
                        )
                )
                .setControllerAdvice(
                        new GlobalExceptionHandler()
                )
                .addFilters(
                        new AuthenticationCacheControlFilter()
                )
                .build();
    }

    @Test
    void shouldRejectMissingAuthenticationService() {

        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationController(null, cookieFactory)
        );
    }

    @Test
    void shouldReturnSuccessfulAuthentication()
            throws Exception {

        UUID userId = UUID.randomUUID();

        AuthenticationResponse response =
                new AuthenticationResponse(
                        TOKEN,
                        "Bearer",
                        900L,
                        userId,
                        "Administrator",
                        EMAIL,
                        UserRole.ADMIN
                );

        IssuedRefreshToken refreshToken =
                new IssuedRefreshToken(
                        new RefreshTokenGenerator().generate().rawToken(),
                        Instant.parse("2026-01-01T00:00:00Z")
                                .plus(Duration.ofDays(7))
                );

        AuthenticationResult result =
                new AuthenticationResult(response, refreshToken);

        LoginRequest expectedRequest =
                new LoginRequest(EMAIL, PASSWORD);

        when(authenticationService.authenticate(
                expectedRequest
        )).thenReturn(result);

        mockMvc.perform(
                        post(LOGIN_PATH)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(VALID_BODY)
                )
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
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
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; HttpOnly")
                ))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("; Secure")
                ))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("SameSite=Lax")
                ))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("Path=/api/v1/auth")
                ))
                .andExpect(header().string(
                        HttpHeaders.SET_COOKIE,
                        containsString("Max-Age=604800")
                ))
                .andExpect(header().exists(
                        HttpHeaders.EXPIRES
                ))
                .andExpect(jsonPath("$.accessToken")
                        .value(TOKEN))
                .andExpect(jsonPath("$.tokenType")
                        .value("Bearer"))
                .andExpect(jsonPath("$.expiresIn")
                        .value(900))
                .andExpect(jsonPath("$.userId")
                        .value(userId.toString()))
                .andExpect(jsonPath("$.fullName")
                        .value("Administrator"))
                .andExpect(jsonPath("$.email")
                        .value(EMAIL))
                .andExpect(jsonPath("$.role")
                        .value("ADMIN"))
                .andExpect(jsonPath("$.password")
                        .doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.tokenHash").doesNotExist())
                .andExpect(content().string(not(containsString(refreshToken.rawToken()))))
                .andExpect(jsonPath("$.passwordHash")
                        .doesNotExist())
                .andExpect(content().string(
                        not(containsString(PASSWORD))
                ));

        verify(authenticationService)
                .authenticate(expectedRequest);

        verifyNoMoreInteractions(authenticationService);
    }

    @Test
    void shouldReturnGenericInvalidCredentialsResponse()
            throws Exception {

        LoginRequest expectedRequest =
                new LoginRequest(EMAIL, PASSWORD);

        when(authenticationService.authenticate(
                expectedRequest
        )).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(
                        post(LOGIN_PATH)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(VALID_BODY)
                )
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA,
                        "no-cache"
                ))
                .andExpect(jsonPath("$.status")
                        .value(401))
                .andExpect(jsonPath("$.title")
                        .value("Unauthorized"))
                .andExpect(jsonPath("$.detail")
                        .value("Invalid email or password"))
                .andExpect(jsonPath("$.code")
                        .value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.timestamp")
                        .isString())
                .andExpect(jsonPath("$.accessToken")
                        .doesNotExist())
                .andExpect(content().string(
                        not(containsString(EMAIL))
                ))
                .andExpect(content().string(
                        not(containsString(PASSWORD))
                ));

        verify(authenticationService)
                .authenticate(expectedRequest);

        verifyNoMoreInteractions(authenticationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"email\":null,\"password\":\"Test-password-2026\"}",
            "{\"email\":\"\",\"password\":\"Test-password-2026\"}",
            "{\"email\":\"invalid-email\",\"password\":\"Test-password-2026\"}",
            "{\"email\":\"admin@example.com\",\"password\":null}",
            "{\"email\":\"admin@example.com\",\"password\":\"\"}",
            "{\"email\":\"admin@example.com\",\"password\":\"   \"}"
    })
    void shouldRejectInvalidLoginRequest(String body)
            throws Exception {

        mockMvc.perform(
                        post(LOGIN_PATH)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(body)
                )
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA,
                        "no-cache"
                ))
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors")
                        .isMap())
                .andExpect(jsonPath("$.accessToken")
                        .doesNotExist())
                .andExpect(content().string(
                        not(containsString(PASSWORD))
                ));

        verifyNoInteractions(authenticationService);
    }

    @Test
    void shouldRejectOversizedPassword()
            throws Exception {

        String oversizedPassword = "x".repeat(73);

        String body = """
                {
                    "email": "admin@example.com",
                    "password": "%s"
                }
                """.formatted(oversizedPassword);

        mockMvc.perform(
                        post(LOGIN_PATH)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(body)
                )
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.password")
                        .isString())
                .andExpect(content().string(
                        not(containsString(oversizedPassword))
                ))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ));

        verifyNoInteractions(authenticationService);
    }

    @Test
    void shouldRejectMalformedJson()
            throws Exception {

        mockMvc.perform(
                        post(LOGIN_PATH)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content(
                                        "{\"password\":\""
                                                + PASSWORD
                                                + "\""
                                )
                )
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.code")
                        .value("INVALID_REQUEST_BODY"))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ))
                .andExpect(content().string(
                        not(containsString(PASSWORD))
                ));

        verifyNoInteractions(authenticationService);
    }

    @Test
    void shouldRejectMissingRequestBody()
            throws Exception {

        mockMvc.perform(
                        post(LOGIN_PATH)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                )
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.code")
                        .value("INVALID_REQUEST_BODY"))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ));

        verifyNoInteractions(authenticationService);
    }

    @Test
    void shouldRejectUnsupportedHttpMethod()
            throws Exception {

        mockMvc.perform(get(LOGIN_PATH))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ));

        verifyNoInteractions(authenticationService);
    }

    @Test
    void shouldRejectUnsupportedContentType()
            throws Exception {

        mockMvc.perform(
                        post(LOGIN_PATH)
                                .contentType(
                                        MediaType.TEXT_PLAIN
                                )
                                .content(VALID_BODY)
                )
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ));

        verifyNoInteractions(authenticationService);
    }
}
