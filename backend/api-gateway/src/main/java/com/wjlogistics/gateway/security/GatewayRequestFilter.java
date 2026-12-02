package com.wjlogistics.gateway.security;

import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@Component
public class GatewayRequestFilter
        implements WebFilter, Ordered {

    public static final String CORRELATION_ID =
            "X-Correlation-ID";

    private static final List<String> UNTRUSTED_HEADERS =
            List.of(
                    "Forwarded",
                    "X-Forwarded-For",
                    "X-Forwarded-Host",
                    "X-Forwarded-Port",
                    "X-Forwarded-Proto",
                    "X-Forwarded-Prefix",
                    "X-Real-IP",
                    "X-User-Id",
                    "X-User-Role",
                    "X-Authenticated-User",
                    "X-Authenticated-Roles");

    @Override
    public int getOrder() {
        return -200;
    }

    @Override
    public Mono<Void> filter(
            ServerWebExchange exchange,
            WebFilterChain chain
    ) {

        String correlationId =
                UUID.randomUUID().toString();

        var request = exchange.getRequest()
                .mutate()
                .headers(headers -> {

                    UNTRUSTED_HEADERS.forEach(
                            headers::remove);

                    headers.set(
                            CORRELATION_ID,
                            correlationId);
                })
                .build();

        var response = exchange.getResponse();

        response.getHeaders().set(
                CORRELATION_ID, correlationId);

        response.beforeCommit(() -> {

            HttpHeaders headers =
                    response.getHeaders();

            headers.set(
                    CORRELATION_ID,
                    correlationId);

            deduplicate(
                    headers,
                    HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);

            deduplicate(
                    headers,
                    HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS);

            deduplicate(
                    headers,
                    HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS);

            return Mono.empty();
        });

        return chain.filter(
                exchange.mutate()
                        .request(request)
                        .build());
    }

    static void deduplicate(
            HttpHeaders headers,
            String name
    ) {

        List<String> values = headers.get(name);

        if (values != null && values.size() > 1) {

            headers.set(name, values.getFirst());
        }
    }
}
