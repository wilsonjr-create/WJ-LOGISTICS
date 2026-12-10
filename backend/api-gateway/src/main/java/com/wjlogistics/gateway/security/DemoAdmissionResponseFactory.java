package com.wjlogistics.gateway.security;

import java.time.*;
import java.util.*;
import org.springframework.http.*;

public final class DemoAdmissionResponseFactory {

    private final Clock clock;
    private final DemoSessionCookieFactory cookies;

    public DemoAdmissionResponseFactory() {
        this(Clock.systemUTC());
    }

    DemoAdmissionResponseFactory(Clock clock) {
        this.clock = Objects.requireNonNull(clock);
        this.cookies = new DemoSessionCookieFactory(clock);
    }

    public ResponseEntity<?> create(
            String workspaceId, String createdAt, String expiresAt,
            String credential, String tokenType) {
        try {
            UUID workspace = UUID.fromString(workspaceId);
            Instant created = Instant.parse(createdAt);
            Instant expires = Instant.parse(expiresAt);

            if (!workspace.toString().equals(workspaceId)
                    || !"Bearer".equals(tokenType)
                    || created.isAfter(clock.instant())
                    || !expires.equals(created.plusSeconds(1800))) {
                return invalidResponse();
            }

            var cookie = cookies.create(credential, expires);

            return response(HttpStatus.CREATED)
                    .header(HttpHeaders.SET_COOKIE, cookie.toString())
                    .body(new SessionMetadata(
                            workspace.toString(),
                            created.toString(), expires.toString()));

        } catch (IllegalArgumentException | DateTimeException
                 | NullPointerException e) {
            return invalidResponse();
        }
    }

    private ResponseEntity<?> invalidResponse() {
        return response(HttpStatus.BAD_GATEWAY)
                .body(Map.of("error", "invalid_demo_response"));
    }

    private ResponseEntity.BodyBuilder response(HttpStatus status) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff");
    }

    public record SessionMetadata(
            String workspaceId, String createdAt, String expiresAt) {}
}
