package com.wjlogistics.gateway.security;

import java.time.Duration;
import java.util.Map;
import org.springframework.core.io.buffer.*;
import org.springframework.http.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public final class DemoAdmissionBodyReader {

    private static final int MAX_BYTES = 4096;
    private final DemoAdmissionJsonDecoder decoder;
    private final Duration timeout;

    public DemoAdmissionBodyReader() {
        this(new DemoAdmissionJsonDecoder(), Duration.ofSeconds(5));
    }

    DemoAdmissionBodyReader(DemoAdmissionJsonDecoder decoder,
                            Duration timeout) {
        this.decoder = decoder;
        this.timeout = timeout;
    }

    public Mono<ResponseEntity<?>> read(Flux<DataBuffer> body) {
        return DataBufferUtils.join(body, MAX_BYTES)
                .timeout(timeout)
                .<ResponseEntity<?>>map(this::decodeAndRelease)
                .switchIfEmpty(Mono.<ResponseEntity<?>>fromSupplier(this::invalid))
                .onErrorResume(error -> Mono.just(invalid()));
    }

    private ResponseEntity<?> decodeAndRelease(DataBuffer buffer) {
        try {
            byte[] bytes = new byte[buffer.readableByteCount()];
            buffer.read(bytes);
            return decoder.decode(bytes);
        } finally {
            DataBufferUtils.release(buffer);
        }
    }

    private ResponseEntity<?> invalid() {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .body(Map.of("error", "invalid_demo_response"));
    }
}
