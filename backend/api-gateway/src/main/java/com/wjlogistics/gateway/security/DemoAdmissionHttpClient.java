package com.wjlogistics.gateway.security;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import io.netty.channel.ChannelOption;
import org.springframework.http.*;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.BodyExtractors;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

public final class DemoAdmissionHttpClient {

    private static final URI DESTINATION = URI.create(
            "http://demo-server:8082/api/demo/v1/session");

    private final URI destination;
    private final WebClient client;
    private final DemoAdmissionBodyReader reader =
            new DemoAdmissionBodyReader();

    public DemoAdmissionHttpClient() {
        this(DESTINATION);
    }

    DemoAdmissionHttpClient(URI destination) {
        this.destination = destination;

        var transport = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 3000)
                .responseTimeout(Duration.ofSeconds(5))
                .followRedirect(false)
                .disableRetry(true);

        client = WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(transport))
                .build();
    }

    public Mono<ResponseEntity<?>> admit() {
        return client.post()
                .uri(destination)
                .accept(MediaType.APPLICATION_JSON)
                .exchangeToMono(this::handle)
                .timeout(Duration.ofSeconds(8))
                .onErrorResume(error -> Mono.just(invalid()));
    }

    private Mono<ResponseEntity<?>> handle(ClientResponse response) {
        int status = response.statusCode().value();

        if (status == 201 && validContentType(response)) {
            return reader.read(
                    response.body(BodyExtractors.toDataBuffers()));
        }

        ResponseEntity<?> result = switch (status) {
            case 429 -> failure(HttpStatus.TOO_MANY_REQUESTS,
                    "demo_rate_limit_exceeded", "60");
            case 503 -> failure(HttpStatus.SERVICE_UNAVAILABLE,
                    "demo_temporarily_unavailable", "30");
            default -> invalid();
        };

        return response.releaseBody().thenReturn(result);
    }

    private boolean validContentType(ClientResponse response) {
        try {
            var headers = response.headers().asHttpHeaders();
            var values = headers.getOrEmpty(HttpHeaders.CONTENT_TYPE);

            if (values.size() != 1
                    || headers.containsHeader(HttpHeaders.CONTENT_ENCODING)) {
                return false;
            }

            var type = MediaType.parseMediaType(values.getFirst());
            return "application".equals(type.getType())
                    && "json".equals(type.getSubtype())
                    && (type.getCharset() == null
                    || StandardCharsets.UTF_8.equals(type.getCharset()));

        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private ResponseEntity<?> invalid() {
        return failure(HttpStatus.BAD_GATEWAY,
                "invalid_demo_response", null);
    }

    private ResponseEntity<?> failure(HttpStatus status,
                                      String code, String retryAfter) {
        var response = ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff");

        if (retryAfter != null) {
            response.header(HttpHeaders.RETRY_AFTER, retryAfter);
        }

        return response.body(Map.of("error", code));
    }
}
