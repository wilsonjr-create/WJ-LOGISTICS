package com.wjlogistics.demo.http;

import com.wjlogistics.backend.identity.demo.application.DemoSessionService;
import com.wjlogistics.backend.identity.demo.application.IssuedDemoSession;
import com.wjlogistics.backend.identity.demo.domain.DemoSession;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DemoSessionControllerTest {

    private static final String PATH =
            "/api/demo/v1/session";

    private static final String TOKEN =
            "wj_demo_" + "A".repeat(43);

    private static final String OTHER_TOKEN =
            "wj_demo_" + "B".repeat(43);

    private static final Instant START =
            Instant.parse("2026-01-01T12:00:00Z");

    private DemoSessionService sessions;

    private MockMvc mvc;

    private DemoSession lease;

    @BeforeEach
    void setUp() {

        sessions = mock(DemoSessionService.class);

        lease = new DemoSession(
                UUID.randomUUID(),
                START,
                START.plusSeconds(1800)
        );

        mvc = MockMvcBuilders.standaloneSetup(
                new DemoSessionController(sessions)
        ).build();
    }

    @Test
    void rejectsMissingSessionService() {

        assertThrows(
                NullPointerException.class,
                () -> new DemoSessionController(null)
        );
    }

    @Test
    void createsSessionWithOpaqueCredential() throws Exception {

        when(sessions.issue()).thenReturn(
                Optional.of(new IssuedDemoSession(lease, TOKEN))
        );

        mvc.perform(post(PATH))
                .andExpect(status().isCreated())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"
                ))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA, "no-cache"
                ))
                .andExpect(header().string(
                        "X-Content-Type-Options", "nosniff"
                ))
                .andExpect(jsonPath("$.workspaceId")
                        .value(lease.workspaceId().toString()))
                .andExpect(jsonPath("$.createdAt")
                        .value(START.toString()))
                .andExpect(jsonPath("$.expiresAt")
                        .value(lease.expiresAt().toString()))
                .andExpect(jsonPath("$.credential")
                        .value(TOKEN))
                .andExpect(jsonPath("$.tokenType")
                        .value("Bearer"));

        verify(sessions).issue();
    }

    @Test
    void rejectsAdmissionWhenCapacityIsReached() throws Exception {

        when(sessions.issue()).thenReturn(Optional.empty());

        mvc.perform(post(PATH))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string(
                        HttpHeaders.RETRY_AFTER, "30"
                ))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"
                ))
                .andExpect(jsonPath("$.error")
                        .value("demo_capacity_reached"))
                .andExpect(jsonPath("$.credential")
                        .doesNotExist());
    }

    @Test
    void rejectsAuthorizationDuringNewAdmission() throws Exception {

        mvc.perform(post(PATH)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + TOKEN
                        ))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("unexpected_authorization"));

        verifyNoInteractions(sessions);
    }

    @Test
    void returnsOnlyAuthorizedWorkspace() throws Exception {

        when(sessions.authorize(TOKEN))
                .thenReturn(Optional.of(lease));

        mvc.perform(get(PATH)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + TOKEN
                        )
                        .param(
                                "workspaceId",
                                UUID.randomUUID().toString()
                        ))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"
                ))
                .andExpect(jsonPath("$.workspaceId")
                        .value(lease.workspaceId().toString()))
                .andExpect(jsonPath("$.credential")
                        .doesNotExist());

        verify(sessions).authorize(TOKEN);
    }

    @Test
    void rejectsMissingMalformedAndPrivateCredentials()
            throws Exception {

        mvc.perform(get(PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(
                        HttpHeaders.WWW_AUTHENTICATE
                ))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"
                ));

        for (String credential : new String[]{
                "",
                "Bearer private.jwt.token",
                "Basic " + TOKEN,
                "Bearer wj_demo_short",
                "Bearer " + TOKEN + ",Bearer " + OTHER_TOKEN
        }) {

            mvc.perform(get(PATH)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    credential
                            ))
                    .andExpect(status().isUnauthorized());
        }

        verifyNoInteractions(sessions);
    }

    @Test
    void rejectsDuplicateAuthorizationHeaders() throws Exception {

        mvc.perform(get(PATH)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + TOKEN,
                                "Bearer " + OTHER_TOKEN
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sessions);
    }

    @Test
    void rejectsInactiveOrUnknownSessions() throws Exception {

        when(sessions.authorize(TOKEN))
                .thenReturn(Optional.empty());

        mvc.perform(get(PATH)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + TOKEN
                        ))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error")
                        .value("invalid_demo_session"))
                .andExpect(jsonPath("$.workspaceId")
                        .doesNotExist());
    }

    @Test
    void revokesAuthenticatedSession() throws Exception {

        when(sessions.revoke(TOKEN)).thenReturn(true);

        mvc.perform(delete(PATH)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + TOKEN
                        ))
                .andExpect(status().isNoContent())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"
                ))
                .andExpect(content().string(""));

        verify(sessions).revoke(TOKEN);
    }

    @Test
    void rejectsRevocationWithoutCredential() throws Exception {

        mvc.perform(delete(PATH))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sessions);
    }

    @Test
    void rejectsRevocationOfInactiveSession() throws Exception {

        when(sessions.revoke(TOKEN)).thenReturn(false);

        mvc.perform(delete(PATH)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + TOKEN
                        ))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sanitizesDatabaseFailure() throws Exception {

        when(sessions.issue()).thenThrow(
                new DataAccessResourceFailureException(
                        "synthetic-sensitive-database-detail"
                )
        );

        var result = mvc.perform(post(PATH))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL, "no-store"
                ))
                .andExpect(jsonPath("$.error")
                        .value("demo_temporarily_unavailable"))
                .andReturn();

        assertFalse(
                result.getResponse()
                        .getContentAsString()
                        .contains("synthetic-sensitive-database-detail")
        );
    }

    @Test
    void doesNotExposePrivateAuthenticationRoutes()
            throws Exception {

        mvc.perform(post("/api/v1/auth/login"))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isNotFound());

        verifyNoInteractions(sessions);
    }

    @Test
    void redactsCredentialsFromResponseString() {

        var response =
                new DemoSessionController.IssuedSessionResponse(
                        lease.workspaceId().toString(),
                        START.toString(),
                        lease.expiresAt().toString(),
                        TOKEN,
                        "Bearer"
                );

        assertFalse(response.toString().contains(TOKEN));

        assertTrue(
                response.toString().contains("REDACTED")
        );
    }

    @Test
    void acceptsCaseInsensitiveBearerScheme() throws Exception {

        when(sessions.authorize(TOKEN))
                .thenReturn(Optional.of(lease));

        mvc.perform(get(PATH)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "bearer " + TOKEN
                        ))
                .andExpect(status().isOk());

        verify(sessions).authorize(TOKEN);
    }
}
