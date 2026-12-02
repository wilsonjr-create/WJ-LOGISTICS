package com.wjlogistics.backend.identity.api;

import com.wjlogistics.backend.identity.application.exception.InvalidRefreshTokenException;
import com.wjlogistics.backend.identity.application.security.RefreshTokenRotationService;
import com.wjlogistics.backend.identity.application.security.RefreshTokenLogoutService;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Objects;

@RestController
@RequestMapping("/api/v1/auth")
public class RefreshTokenController {

    private final RefreshTokenRotationService rotationService;

    private final RefreshTokenCookieFactory cookieFactory;

    private final RefreshTokenLogoutService logoutService;

    public RefreshTokenController(
            RefreshTokenRotationService rotationService,
            RefreshTokenCookieFactory cookieFactory,
            RefreshTokenLogoutService logoutService
    ) {

        this.rotationService = Objects.requireNonNull(
                rotationService,
                "Refresh token rotation service is required"
        );

        this.cookieFactory = Objects.requireNonNull(
                cookieFactory,
                "Refresh token cookie factory is required"
        );

        this.logoutService = Objects.requireNonNull(
                logoutService,
                "Refresh token logout service is required"
        );
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(HttpServletRequest request) {

        try {

            String rawToken = extractRefreshToken(request);

            var result = rotationService.rotate(rawToken);

            var cookie = cookieFactory.create(
                    result.refreshToken()
            );

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.PRAGMA, "no-cache")
                    .header(HttpHeaders.SET_COOKIE, cookie.toString())
                    .body(result.response());

        } catch (InvalidRefreshTokenException exception) {

            // Credential rejection occurs after transaction completion.
            // Do not catch infrastructure failures here.

            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid refresh token"
            );

            problem.setTitle("Unauthorized");

            problem.setProperty(
                    "code",
                    "INVALID_REFRESH_TOKEN"
            );

            problem.setProperty(
                    "timestamp",
                    Instant.now().toString()
            );

            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.PRAGMA, "no-cache")
                    .header(
                            HttpHeaders.SET_COOKIE,
                            cookieFactory.clear().toString()
                    )
                    .body(problem);
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {

        String rawToken;

        try {
            rawToken = extractRefreshToken(request);
        } catch (InvalidRefreshTokenException exception) {
            rawToken = null;
        }

        logoutService.logout(rawToken);

        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header(
                        HttpHeaders.SET_COOKIE,
                        cookieFactory.clear().toString()
                )
                .build();
    }

    private static String extractRefreshToken(
            HttpServletRequest request
    ) {

        Cookie[] cookies = request.getCookies();

        if (cookies == null) {
            throw new InvalidRefreshTokenException();
        }

        String rawToken = null;

        boolean found = false;

        for (Cookie cookie : cookies) {

            if (!RefreshTokenCookieFactory.COOKIE_NAME.equals(
                    cookie.getName()
            )) {
                continue;
            }

            // Reject ambiguous credentials rather than selecting
            // an arbitrary cookie when duplicate names are present.
            if (found) {
                throw new InvalidRefreshTokenException();
            }

            found = true;

            rawToken = cookie.getValue();
        }

        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }

        return rawToken;
    }
}
