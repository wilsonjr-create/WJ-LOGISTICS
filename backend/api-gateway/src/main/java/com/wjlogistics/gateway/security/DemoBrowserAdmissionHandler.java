package com.wjlogistics.gateway.security;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.http.*;
import reactor.core.publisher.Mono;

public final class DemoBrowserAdmissionHandler {

    private final DemoBrowserRequestPolicy policy;
    private final DemoBrowserCredentialExtractor extractor =
            new DemoBrowserCredentialExtractor();

    private final Supplier<Mono<ResponseEntity<?>>> admission;

    public DemoBrowserAdmissionHandler(String origin) {
        this(origin, new DemoAdmissionHttpClient()::admit);
    }

    DemoBrowserAdmissionHandler(String origin,
            Supplier<Mono<ResponseEntity<?>>> admission) {
        this.policy = new DemoBrowserRequestPolicy(origin);
        this.admission = Objects.requireNonNull(admission);
    }

    public Mono<ResponseEntity<?>> handle(
            HttpMethod method, HttpHeaders headers) {

        return Mono.defer(() -> {
            if (!HttpMethod.POST.equals(method)) {
                return Mono.just(error(HttpStatus.METHOD_NOT_ALLOWED,
                        "demo_method_not_allowed"));
            }

            if (!policy.allows(method, headers)) {
                return Mono.just(error(HttpStatus.FORBIDDEN,
                        "demo_request_forbidden"));
            }

            try {
                if (extractor.extract(headers).isPresent()) {
                    return Mono.just(error(HttpStatus.CONFLICT,
                            "demo_session_already_present"));
                }
            } catch (IllegalArgumentException e) {
                return Mono.just(error(HttpStatus.BAD_REQUEST,
                        "invalid_demo_cookie"));
            }

            return Mono.defer(admission)
                    .switchIfEmpty(Mono.fromSupplier(this::unavailable))
                    .onErrorResume(e -> Mono.just(unavailable()));
        });
    }

    private ResponseEntity<?> unavailable() {
        return error(HttpStatus.BAD_GATEWAY, "invalid_demo_response");
    }

    private ResponseEntity<?> error(HttpStatus status, String code) {
        var response = ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff");

        if (status == HttpStatus.METHOD_NOT_ALLOWED) {
            response.allow(HttpMethod.POST);
        }

        return response.body(Map.of("error", code));
    }
}
