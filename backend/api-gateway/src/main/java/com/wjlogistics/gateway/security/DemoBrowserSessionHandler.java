package com.wjlogistics.gateway.security;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.http.*;
import reactor.core.publisher.Mono;

public final class DemoBrowserSessionHandler {

    private final DemoBrowserRequestPolicy policy;
    private final DemoBrowserCredentialExtractor extractor =
            new DemoBrowserCredentialExtractor();
    private final DemoSessionCookieFactory cookies =
            new DemoSessionCookieFactory();

    private final Function<String, Mono<ResponseEntity<?>>> current;
    private final Function<String, Mono<ResponseEntity<?>>> revoke;

    public DemoBrowserSessionHandler(String origin) {
        this(origin, new DemoSessionHttpClient());
    }

    private DemoBrowserSessionHandler(String origin,
                                      DemoSessionHttpClient client) {
        this(origin, client::current, client::revoke);
    }

    DemoBrowserSessionHandler(String origin,
            Function<String, Mono<ResponseEntity<?>>> current,
            Function<String, Mono<ResponseEntity<?>>> revoke) {
        this.policy = new DemoBrowserRequestPolicy(origin);
        this.current = Objects.requireNonNull(current);
        this.revoke = Objects.requireNonNull(revoke);
    }

    public Mono<ResponseEntity<?>> handle(
            HttpMethod method, HttpHeaders headers) {

        return Mono.defer(() -> {
            boolean deleting = HttpMethod.DELETE.equals(method);

            if (!deleting && !HttpMethod.GET.equals(method))
                return Mono.just(response(HttpStatus.METHOD_NOT_ALLOWED)
                        .allow(HttpMethod.GET, HttpMethod.DELETE)
                        .body(Map.of("error", "demo_method_not_allowed")));

            if (!policy.allows(method, headers))
                return Mono.just(error(HttpStatus.FORBIDDEN,
                        "demo_request_forbidden"));

            String credential;

            try {
                credential = extractor.extract(headers).orElse(null);
            } catch (IllegalArgumentException e) {
                return Mono.just(error(HttpStatus.BAD_REQUEST,
                        "invalid_demo_cookie"));
            }

            if (credential == null) {
                return Mono.just(deleting
                        ? cleared(HttpStatus.NO_CONTENT)
                        : error(HttpStatus.UNAUTHORIZED,
                                "invalid_demo_session"));
            }

            var operation = deleting ? revoke : current;

            return Mono.defer(() -> operation.apply(credential))
                    .<ResponseEntity<?>>map(result -> {
                        int status = result.getStatusCode().value();

                        if (status == 401)
                            return cleared(deleting
                                    ? HttpStatus.NO_CONTENT
                                    : HttpStatus.UNAUTHORIZED);

                        if (deleting && status == 204)
                            return cleared(HttpStatus.NO_CONTENT);

                        if (!deleting && status == 200
                                && result.getBody() instanceof
                                DemoAdmissionResponseFactory.SessionMetadata metadata)
                            return response(HttpStatus.OK).body(metadata);

                        if (status == 429)
                            return response(HttpStatus.TOO_MANY_REQUESTS)
                                    .header(HttpHeaders.RETRY_AFTER, "60")
                                    .body(Map.of("error",
                                            "demo_rate_limit_exceeded"));

                        if (status == 503)
                            return response(HttpStatus.SERVICE_UNAVAILABLE)
                                    .header(HttpHeaders.RETRY_AFTER, "30")
                                    .body(Map.of("error",
                                            "demo_temporarily_unavailable"));

                        return invalid();
                    })
                    .switchIfEmpty(Mono.fromSupplier(this::invalid))
                    .onErrorResume(e -> Mono.just(invalid()));
        });
    }

    private ResponseEntity<?> cleared(HttpStatus status) {
        var builder = response(status)
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString());

        return status == HttpStatus.NO_CONTENT
                ? builder.build()
                : builder.body(Map.of("error", "invalid_demo_session"));
    }

    private ResponseEntity<?> invalid() {
        return error(HttpStatus.BAD_GATEWAY, "invalid_demo_response");
    }

    private ResponseEntity<?> error(HttpStatus status, String code) {
        return response(status).body(Map.of("error", code));
    }

    private ResponseEntity.BodyBuilder response(HttpStatus status) {
        var builder = ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff");

        if (status != HttpStatus.NO_CONTENT)
            builder.contentType(MediaType.APPLICATION_JSON);

        return builder;
    }
}
