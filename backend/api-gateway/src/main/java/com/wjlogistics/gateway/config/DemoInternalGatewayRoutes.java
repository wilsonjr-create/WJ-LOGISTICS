package com.wjlogistics.gateway.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import com.wjlogistics.gateway.security.DemoPeerAdmissionFilter;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "wjlogistics.gateway.demo",
        name = "internal-routing-enabled",
        havingValue = "true")
public class DemoInternalGatewayRoutes {

    static final String PATH = "/internal/demo/admission";
    static final String KEY_HEADER = "X-WJ-Demo-Internal-Key";

    @Bean
    RouteLocator demoInternalRoutes(
            RouteLocatorBuilder builder,
            @Value("${server.address:127.0.0.1}") String bind,
            @Value("${wjlogistics.gateway.demo.internal-key:}") String key) {

        return routes(builder, bind, key, "http://demo-server:8082");
    }

    static RouteLocator routes(RouteLocatorBuilder builder,
                               String bind, String key, String destination) {
        if (!"127.0.0.1".equals(bind))
            throw new IllegalArgumentException("Internal demo requires loopback");

        if (key == null || !key.matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException("Invalid internal demo key");

        return builder.routes()
                .route("demo-internal-admission", r -> r
                        .path(PATH)
                        .and().method(HttpMethod.POST)
                        .filters(f -> f
                                .filter(internalAccess(key))
                                .filter(new DemoPeerAdmissionFilter())
                                .setPath("/api/demo/v1/session"))
                        .uri(destination))
                .build();
    }

    static GatewayFilter internalAccess(String key) {
        byte[] expected = key.getBytes(StandardCharsets.US_ASCII);

        return (exchange, chain) -> {
            var request = exchange.getRequest();
            var headers = request.getHeaders();
            var values = headers.getOrEmpty(KEY_HEADER);
            var remote = request.getRemoteAddress();

            boolean trusted = remote != null
                    && remote.getAddress() != null
                    && remote.getAddress().isLoopbackAddress()
                    && values.size() == 1
                    && MessageDigest.isEqual(expected,
                       values.getFirst().getBytes(StandardCharsets.UTF_8))
                    && !headers.containsHeader("Authorization")
                    && !headers.containsHeader("Cookie")
                    && !headers.containsHeader("Origin");

            if (!trusted) {
                var response = exchange.getResponse();
                response.setStatusCode(HttpStatus.FORBIDDEN);
                response.getHeaders().setCacheControl("no-store");
                return response.setComplete();
            }

            var sanitized = request.mutate()
                    .headers(h -> h.remove(KEY_HEADER)).build();

            return chain.filter(exchange.mutate()
                    .request(sanitized).build());
        };
    }
}