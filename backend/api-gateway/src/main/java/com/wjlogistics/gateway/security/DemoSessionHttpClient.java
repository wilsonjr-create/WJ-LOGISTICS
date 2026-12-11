package com.wjlogistics.gateway.security;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import io.netty.channel.ChannelOption;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.*;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.BodyExtractors;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

public final class DemoSessionHttpClient {

    private final URI destination;
    private final WebClient client;
    private final DemoSessionMetadataDecoder decoder =
            new DemoSessionMetadataDecoder();

    public DemoSessionHttpClient() {
        this(URI.create("http://demo-server:8082/api/demo/v1/session"));
    }

    DemoSessionHttpClient(URI destination) {
        this.destination = destination;
        client = WebClient.builder().clientConnector(
                new ReactorClientHttpConnector(HttpClient.create()
                        .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 3000)
                        .responseTimeout(Duration.ofSeconds(5))
                        .followRedirect(false)
                        .disableRetry(true))).build();
    }

    public Mono<ResponseEntity<?>> current(String credential) {
        return send(HttpMethod.GET, credential);
    }

    public Mono<ResponseEntity<?>> revoke(String credential) {
        return send(HttpMethod.DELETE, credential);
    }

    private Mono<ResponseEntity<?>> send(HttpMethod method, String credential) {
        if (credential == null || !credential.matches("wj_demo_[A-Za-z0-9_-]{43}"))
            return Mono.just(unauthorized());

        return client.method(method).uri(destination)
                .headers(h -> h.setBearerAuth(credential))
                .accept(MediaType.APPLICATION_JSON)
                .exchangeToMono(r -> handle(method, r))
                .timeout(Duration.ofSeconds(8))
                .onErrorResume(e -> Mono.just(invalid()));
    }

    private Mono<ResponseEntity<?>> handle(HttpMethod method, ClientResponse r) {
        int status = r.statusCode().value();

        if (HttpMethod.GET.equals(method) && status == 200 && validJson(r)) {
            return DataBufferUtils.join(r.body(BodyExtractors.toDataBuffers()), 4096)
                    .timeout(Duration.ofSeconds(5))
                    .<ResponseEntity<?>>map(buffer -> {
                        try {
                            byte[] bytes = new byte[buffer.readableByteCount()];
                            buffer.read(bytes);
                            return decoder.decode(bytes);
                        } finally {
                            DataBufferUtils.release(buffer);
                        }
                    })
                    .switchIfEmpty(Mono.fromSupplier(this::invalid));
        }

        ResponseEntity<?> result = switch (status) {
            case 204 -> HttpMethod.DELETE.equals(method)
                    ? response(HttpStatus.NO_CONTENT).build() : invalid();
            case 401 -> unauthorized();
            case 429 -> response(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, "60")
                    .body(Map.of("error", "demo_rate_limit_exceeded"));
            case 503 -> response(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, "30")
                    .body(Map.of("error", "demo_temporarily_unavailable"));
            default -> invalid();
        };

        return r.releaseBody().thenReturn(result);
    }

    private boolean validJson(ClientResponse r) {
        try {
            var h = r.headers().asHttpHeaders();
            var values = h.getOrEmpty(HttpHeaders.CONTENT_TYPE);
            if (values.size() != 1 || h.containsHeader(HttpHeaders.CONTENT_ENCODING))
                return false;
            var type = MediaType.parseMediaType(values.getFirst());
            return "application".equals(type.getType())
                    && "json".equals(type.getSubtype())
                    && (type.getCharset() == null
                    || StandardCharsets.UTF_8.equals(type.getCharset()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private ResponseEntity<?> unauthorized() {
        return response(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "invalid_demo_session"));
    }

    private ResponseEntity<?> invalid() {
        return response(HttpStatus.BAD_GATEWAY)
                .body(Map.of("error", "invalid_demo_response"));
    }

    private ResponseEntity.BodyBuilder response(HttpStatus status) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff");
    }
}
