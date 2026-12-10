package com.wjlogistics.gateway.security;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import reactor.core.publisher.Mono;
import static org.junit.jupiter.api.Assertions.*;

class DemoBrowserAdmissionHandlerTest {

    private static final String ORIGIN = "https://demo.example.com";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String PAIR = "__Host-wj_demo=" + TOKEN;

    private final AtomicInteger calls = new AtomicInteger();

    private final DemoBrowserAdmissionHandler handler =
            new DemoBrowserAdmissionHandler(ORIGIN, () -> {
                calls.incrementAndGet();
                return Mono.just(ResponseEntity.status(201)
                        .body(Map.of("workspaceId", "synthetic")));
            });

    private HttpHeaders valid() {
        var headers = new HttpHeaders();
        headers.setOrigin(ORIGIN);
        headers.set("X-WJ-Demo-Request", "1");
        headers.set("Sec-Fetch-Site", "same-origin");
        return headers;
    }

    private ResponseEntity<?> send(HttpMethod method, HttpHeaders headers) {
        return handler.handle(method, headers).block(Duration.ofSeconds(2));
    }

    private void denied(ResponseEntity<?> response, HttpStatus status,
                        String code) {
        assertEquals(status, response.getStatusCode());
        assertEquals(Map.of("error", code), response.getBody());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertNull(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertEquals(0, calls.get());
    }

    @Test void admitsValidBrowserRequest() {
        var pending = handler.handle(HttpMethod.POST, valid());
        assertEquals(0, calls.get());
        assertEquals(HttpStatus.CREATED,
                pending.block(Duration.ofSeconds(2)).getStatusCode());
        assertEquals(1, calls.get());
    }

    @Test void rejectsWrongMethod() {
        denied(send(HttpMethod.GET, valid()),
                HttpStatus.METHOD_NOT_ALLOWED, "demo_method_not_allowed");
    }

    @Test void rejectsForeignOrigin() {
        var h = valid();
        h.setOrigin("https://other.example.com");
        denied(send(HttpMethod.POST, h),
                HttpStatus.FORBIDDEN, "demo_request_forbidden");
    }

    @Test void rejectsMissingCsrfMarker() {
        var h = valid();
        h.remove("X-WJ-Demo-Request");
        denied(send(HttpMethod.POST, h),
                HttpStatus.FORBIDDEN, "demo_request_forbidden");
    }

    @Test void rejectsPrivateAndInternalAuthentication() {
        var h = valid();
        h.setBearerAuth("synthetic-private-token");
        denied(send(HttpMethod.POST, h),
                HttpStatus.FORBIDDEN, "demo_request_forbidden");
        h.remove(HttpHeaders.AUTHORIZATION);
        h.set("X-WJ-Demo-Internal-Key", "synthetic");
        denied(send(HttpMethod.POST, h),
                HttpStatus.FORBIDDEN, "demo_request_forbidden");
    }

    @Test void rejectsMalformedAndDuplicateCookies() {
        var h = valid();
        h.set(HttpHeaders.COOKIE, PAIR + "; " + PAIR);
        denied(send(HttpMethod.POST, h),
                HttpStatus.BAD_REQUEST, "invalid_demo_cookie");
        h.set(HttpHeaders.COOKIE, "__Host-wj_demo=invalid");
        denied(send(HttpMethod.POST, h),
                HttpStatus.BAD_REQUEST, "invalid_demo_cookie");
    }

    @Test void refusesAdmissionWithExistingCookie() {
        var h = valid();
        h.set(HttpHeaders.COOKIE, PAIR);
        denied(send(HttpMethod.POST, h),
                HttpStatus.CONFLICT, "demo_session_already_present");
    }

    @Test void sanitizesUpstreamFailure() {
        var failing = new DemoBrowserAdmissionHandler(ORIGIN,
                () -> Mono.error(new IllegalStateException(TOKEN)));
        denied(failing.handle(HttpMethod.POST, valid())
                .block(Duration.ofSeconds(2)),
                HttpStatus.BAD_GATEWAY, "invalid_demo_response");
    }

    @Test void rejectsEmptyUpstreamResponse() {
        var empty = new DemoBrowserAdmissionHandler(ORIGIN, Mono::empty);
        denied(empty.handle(HttpMethod.POST, valid())
                .block(Duration.ofSeconds(2)),
                HttpStatus.BAD_GATEWAY, "invalid_demo_response");

        assertNotNull(new DemoBrowserAdmissionHandler(ORIGIN));
    }
}
