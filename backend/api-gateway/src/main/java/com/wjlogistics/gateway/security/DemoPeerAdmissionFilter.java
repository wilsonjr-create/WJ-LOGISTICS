package com.wjlogistics.gateway.security;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Explicitly attach only to the future demo admission route. */
public final class DemoPeerAdmissionFilter implements GatewayFilter {

    private final DemoPeerRateLimiter limiter;

    public DemoPeerAdmissionFilter() {
        this(new DemoPeerRateLimiter());
    }

    DemoPeerAdmissionFilter(DemoPeerRateLimiter limiter) {
        this.limiter = Objects.requireNonNull(limiter);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange,
                             GatewayFilterChain chain) {
        var remote = exchange.getRequest().getRemoteAddress();

        if (remote == null || remote.getAddress() == null) {
            return reject(exchange, HttpStatus.FORBIDDEN,
                    "demo_peer_unavailable", 0);
        }

        long retry = limiter.retryAfterSeconds(remote.getAddress());
        if (retry == 0) return chain.filter(exchange);

        return reject(exchange, HttpStatus.TOO_MANY_REQUESTS,
                "demo_peer_rate_limit_exceeded", retry);
    }

    private Mono<Void> reject(ServerWebExchange exchange,
                              HttpStatus status, String code, long retry) {
        var response = exchange.getResponse();
        response.setStatusCode(status);
        var headers = response.getHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setCacheControl("no-store");
        headers.set("Pragma", "no-cache");
        headers.set("X-Content-Type-Options", "nosniff");
        if (retry > 0) headers.set("Retry-After", Long.toString(retry));

        byte[] body = ("{\"error\":\"" + code + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }
}