package com.wjlogistics.demo.http;

import com.wjlogistics.backend.identity.demo.application.DemoSessionService;
import com.wjlogistics.backend.identity.demo.domain.DemoSession;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Internal HTTP boundary for the isolated demonstration.
 *
 * Intentionally outside com.wjlogistics.backend component scanning.
 * Requires explicit registration in a dedicated runtime.
 *
 * Credentials must not be forwarded directly to public browsers
 * before secure credential delivery is implemented.
 */
@RestController
@RequestMapping("/api/demo/v1/session")
public final class DemoSessionController {

    private static final Pattern AUTHORIZATION_PATTERN =
            Pattern.compile(
                    "(?i:Bearer) (wj_demo_[A-Za-z0-9_-]{43})"
            );

    private final DemoSessionService sessions;

    private final DemoAdmissionRateLimiter admissionLimiter =
            new DemoAdmissionRateLimiter();

    public DemoSessionController(DemoSessionService sessions) {

        this.sessions = Objects.requireNonNull(
                sessions, "Demo session service is required"
        );
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> issue(HttpServletRequest request) {

        long retryAfter = admissionLimiter.retryAfterSeconds();

        if (retryAfter > 0) {

            return response(HttpStatus.TOO_MANY_REQUESTS)
                    .header(
                            HttpHeaders.RETRY_AFTER,
                            Long.toString(retryAfter)
                    )
                    .body(Map.of(
                            "error", "demo_rate_limit_exceeded"
                    ));
        }

        if (request.getHeader(HttpHeaders.AUTHORIZATION) != null) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "unexpected_authorization"
            );
        }

        var issued = sessions.issue();

        if (issued.isEmpty()) {

            return response(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, "30")
                    .body(Map.of(
                            "error", "demo_capacity_reached"
                    ));
        }

        var result = issued.orElseThrow();

        var session = result.session();

        return response(HttpStatus.CREATED)
                .body(new IssuedSessionResponse(
                        session.workspaceId().toString(),
                        session.createdAt().toString(),
                        session.expiresAt().toString(),
                        result.credential(),
                        "Bearer"
                ));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> current(HttpServletRequest request) {

        return credential(request)
                .flatMap(sessions::authorize)
                .<ResponseEntity<?>>map(session ->
                        response(HttpStatus.OK)
                                .body(SessionResponse.from(session))
                )
                .orElseGet(this::unauthorized);
    }

    @DeleteMapping
    public ResponseEntity<?> revoke(HttpServletRequest request) {

        var credential = credential(request);

        if (credential.isEmpty()
                || !sessions.revoke(credential.orElseThrow())) {

            return unauthorized();
        }

        return response(HttpStatus.NO_CONTENT).build();
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> databaseUnavailable() {

        return error(
                HttpStatus.SERVICE_UNAVAILABLE,
                "demo_temporarily_unavailable"
        );
    }

    private static Optional<String> credential(
            HttpServletRequest request
    ) {

        var headers = Collections.list(
                request.getHeaders(HttpHeaders.AUTHORIZATION)
        );

        if (headers.size() != 1) {
            return Optional.empty();
        }

        var matcher = AUTHORIZATION_PATTERN.matcher(
                headers.getFirst()
        );

        if (!matcher.matches()) {
            return Optional.empty();
        }

        return Optional.of(matcher.group(1));
    }

    private ResponseEntity<?> unauthorized() {

        return response(HttpStatus.UNAUTHORIZED)
                .header(
                        HttpHeaders.WWW_AUTHENTICATE,
                        "Bearer realm=\"wj-demo\""
                )
                .body(Map.of(
                        "error", "invalid_demo_session"
                ));
    }

    private static ResponseEntity<?> error(
            HttpStatus status,
            String code
    ) {

        return response(status)
                .body(Map.of("error", code));
    }

    private static ResponseEntity.BodyBuilder response(
            HttpStatus status
    ) {

        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff");
    }

    public record SessionResponse(
            String workspaceId,
            String createdAt,
            String expiresAt
    ) {

        static SessionResponse from(DemoSession session) {

            return new SessionResponse(
                    session.workspaceId().toString(),
                    session.createdAt().toString(),
                    session.expiresAt().toString()
            );
        }
    }

    public record IssuedSessionResponse(
            String workspaceId,
            String createdAt,
            String expiresAt,
            String credential,
            String tokenType
    ) {

        @Override
        public String toString() {

            return "IssuedSessionResponse[workspaceId="
                    + workspaceId
                    + ", credential=REDACTED]";
        }
    }
}
