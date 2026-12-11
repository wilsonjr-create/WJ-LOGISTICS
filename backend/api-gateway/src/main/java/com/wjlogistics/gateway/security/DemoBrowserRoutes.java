package com.wjlogistics.gateway.security;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.http.*;
import org.springframework.web.reactive.function.server.*;
import reactor.core.publisher.Mono;

/** Standalone demo router. Never register in the private gateway. */
public final class DemoBrowserRoutes {

    public static final String PATH = "/api/demo/v1/session";

    private final String origin;
    private final Supplier<Mono<ResponseEntity<?>>> admission;
    private final DemoBrowserSessionHandler lifecycle;
    private final DemoPeerRateLimiter limiter;

    public DemoBrowserRoutes(String origin) {
        this(origin, new DemoAdmissionHttpClient()::admit,
                new DemoBrowserSessionHandler(origin),
                new DemoPeerRateLimiter());
    }

    DemoBrowserRoutes(String origin,
            Supplier<Mono<ResponseEntity<?>>> admission,
            DemoBrowserSessionHandler lifecycle,
            DemoPeerRateLimiter limiter) {
        new DemoBrowserRequestPolicy(origin);
        this.origin = origin;
        this.admission = Objects.requireNonNull(admission);
        this.lifecycle = Objects.requireNonNull(lifecycle);
        this.limiter = Objects.requireNonNull(limiter);
    }

    public RouterFunction<ServerResponse> router() {
        return RouterFunctions.route(
                RequestPredicates.all(), this::handle);
    }

    private Mono<ServerResponse> handle(ServerRequest request) {

        if (!PATH.equals(request.uri().getRawPath())
                || request.uri().getRawQuery() != null) {
            return render(error(HttpStatus.NOT_FOUND,
                    "demo_route_not_found", 0));
        }

        HttpMethod method = request.method();
        var headers = request.headers().asHttpHeaders();

        if (HttpMethod.POST.equals(method)) {
            var handler = new DemoBrowserAdmissionHandler(origin,
                    () -> admit(request.remoteAddress().orElse(null)));

            return handler.handle(method, headers)
                    .flatMap(this::render);
        }

        if (HttpMethod.GET.equals(method)
                || HttpMethod.DELETE.equals(method)) {
            return lifecycle.handle(method, headers)
                    .flatMap(this::render);
        }

        return render(ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .allow(HttpMethod.GET, HttpMethod.POST, HttpMethod.DELETE)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .body(Map.of("error", "demo_method_not_allowed")));
    }

    private Mono<ResponseEntity<?>> admit(InetSocketAddress peer) {
        if (peer == null || peer.getAddress() == null) {
            return Mono.just(error(HttpStatus.FORBIDDEN,
                    "demo_peer_unavailable", 0));
        }

        long retry = limiter.retryAfterSeconds(peer.getAddress());

        if (retry > 0) {
            return Mono.just(error(HttpStatus.TOO_MANY_REQUESTS,
                    "demo_peer_rate_limit_exceeded", retry));
        }

        return Mono.defer(admission);
    }

    private ResponseEntity<?> error(
            HttpStatus status, String code, long retry) {

        var builder = ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff");

        if (retry > 0)
            builder.header(HttpHeaders.RETRY_AFTER, Long.toString(retry));

        return builder.body(Map.of("error", code));
    }

    private Mono<ServerResponse> render(ResponseEntity<?> result) {
        var builder = ServerResponse.status(result.getStatusCode())
                .headers(h -> h.addAll(result.getHeaders()));

        return result.getBody() == null
                ? builder.build()
                : builder.bodyValue(result.getBody());
    }
}
