package com.wjlogistics.backend.identity.api;

import com.wjlogistics.backend.identity.application.dto.LoginRequest;
import com.wjlogistics.backend.identity.application.dto.AuthenticationResponse;
import com.wjlogistics.backend.identity.application.security.AuthenticationResult;
import com.wjlogistics.backend.identity.application.security.AuthenticationService;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthenticationController {

    private final AuthenticationService authenticationService;

    private final RefreshTokenCookieFactory cookieFactory;

    public AuthenticationController(
            AuthenticationService authenticationService,
            RefreshTokenCookieFactory cookieFactory
    ) {

        this.authenticationService = Objects.requireNonNull(
                authenticationService,
                "Authentication service is required"
        );

        this.cookieFactory = Objects.requireNonNull(
                cookieFactory,
                "Refresh token cookie factory is required"
        );
    }

    @PostMapping(
            value = "/login",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<AuthenticationResponse> login(
            @Valid @RequestBody LoginRequest request
    ) {

        AuthenticationResult result =
                authenticationService.authenticate(request);

        ResponseCookie refreshCookie =
                cookieFactory.create(result.refreshToken());

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header(HttpHeaders.SET_COOKIE, refreshCookie.toString())
                .body(result.response());
    }
}
