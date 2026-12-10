package com.wjlogistics.gateway.security;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Map;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.*;
import org.springframework.http.*;
import reactor.core.publisher.Flux;
import static org.junit.jupiter.api.Assertions.*;

class DemoAdmissionBodyReaderTest {

    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String JSON = """
            {"workspaceId":"12345678-1234-1234-1234-123456789abc",
            "createdAt":"2026-01-01T12:00:00Z",
            "expiresAt":"2026-01-01T12:30:00Z",
            "credential":"%s","tokenType":"Bearer"}
            """.formatted(TOKEN);

    private final DemoAdmissionJsonDecoder decoder =
            new DemoAdmissionJsonDecoder(Clock.fixed(
                    Instant.parse("2026-01-01T12:00:00Z"), ZoneOffset.UTC));

    private final DemoAdmissionBodyReader reader =
            new DemoAdmissionBodyReader(decoder, Duration.ofSeconds(5));

    private DataBuffer buffer(String value) {
        return DefaultDataBufferFactory.sharedInstance.wrap(
                value.getBytes(StandardCharsets.UTF_8));
    }

    private ResponseEntity<?> read(Flux<DataBuffer> body) {
        return reader.read(body).block(Duration.ofSeconds(10));
    }

    private void rejected(ResponseEntity<?> result) {
        assertNotNull(result);
        assertEquals(HttpStatus.BAD_GATEWAY, result.getStatusCode());
        assertEquals(Map.of("error", "invalid_demo_response"), result.getBody());
        assertEquals("no-store", result.getHeaders().getCacheControl());
        assertNull(result.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
    }

    @Test void acceptsFragmentedResponseAndReleasesBuffers() {
        var factory = new NettyDataBufferFactory(
                io.netty.buffer.UnpooledByteBufAllocator.DEFAULT);
        var first = Unpooled.copiedBuffer(
                JSON.substring(0, 80), StandardCharsets.UTF_8);
        var second = Unpooled.copiedBuffer(
                JSON.substring(80), StandardCharsets.UTF_8);

        var result = read(Flux.just(factory.wrap(first), factory.wrap(second)));

        assertEquals(HttpStatus.CREATED, result.getStatusCode());
        assertFalse(result.getBody().toString().contains(TOKEN));
        assertNotNull(result.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertEquals(0, first.refCnt());
        assertEquals(0, second.refCnt());
    }

    @Test void acceptsExactSizeLimit() {
        assertEquals(HttpStatus.CREATED,
                read(Flux.just(buffer(JSON +
                        " ".repeat(4096 - JSON.length())))).getStatusCode());
    }

    @Test void rejectsOversizedSingleBuffer() {
        rejected(read(Flux.just(buffer("x".repeat(4097)))));
    }

    @Test void rejectsOversizedFragmentedResponse() {
        rejected(read(Flux.just(buffer("x".repeat(2048)),
                buffer("x".repeat(2049)))));
    }

    @Test void rejectsEmptyResponse() {
        rejected(new DemoAdmissionBodyReader()
                .read(Flux.empty()).block(Duration.ofSeconds(10)));
    }

    @Test void sanitizesStreamFailureAndReleasesBuffer() {
        var raw = Unpooled.copiedBuffer(TOKEN, StandardCharsets.UTF_8);
        var factory = new NettyDataBufferFactory(
                io.netty.buffer.UnpooledByteBufAllocator.DEFAULT);

        rejected(read(Flux.concat(
                Flux.just(factory.wrap(raw)),
                Flux.error(new IllegalStateException(TOKEN)))));

        assertEquals(0, raw.refCnt());
    }

    @Test void rejectsStalledResponse() {
        var fast = new DemoAdmissionBodyReader(
                decoder, Duration.ofMillis(50));
        rejected(fast.read(Flux.never()).block(Duration.ofSeconds(3)));
    }

    @Test void rejectsInvalidJson() {
        rejected(read(Flux.just(buffer("{invalid-json"))));
    }
}
