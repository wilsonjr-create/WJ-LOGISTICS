package com.wjlogistics.gateway.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.springframework.http.*;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

public final class DemoSessionMetadataDecoder {

    private final Clock clock;
    private final JsonMapper mapper = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    public DemoSessionMetadataDecoder() {
        this(Clock.systemUTC());
    }

    DemoSessionMetadataDecoder(Clock clock) {
        this.clock = Objects.requireNonNull(clock);
    }

    public ResponseEntity<?> decode(byte[] body) {
        if (body == null || body.length == 0 || body.length > 4096)
            return invalid();

        try {
            String json = StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(body)).toString();
            var root = mapper.readTree(json);

            if (root == null || !root.isObject() || root.size() != 3)
                return invalid();

            for (String field : List.of("workspaceId","createdAt","expiresAt")) {
                if (root.get(field) == null || !root.get(field).isString())
                    return invalid();
            }

            String id = root.get("workspaceId").asString();
            Instant created = Instant.parse(root.get("createdAt").asString());
            Instant expires = Instant.parse(root.get("expiresAt").asString());
            Instant now = clock.instant();

            if (!UUID.fromString(id).toString().equals(id)
                    || created.isAfter(now)
                    || !expires.equals(created.plusSeconds(1800))
                    || !expires.isAfter(now))
                return invalid();

            return response(HttpStatus.OK).body(
                    new DemoAdmissionResponseFactory.SessionMetadata(
                            id, created.toString(), expires.toString()));

        } catch (java.nio.charset.CharacterCodingException | RuntimeException e) {
            return invalid();
        }
    }

    private ResponseEntity<?> invalid() {
        return response(HttpStatus.BAD_GATEWAY)
                .body(Map.of("error","invalid_demo_response"));
    }

    private ResponseEntity.BodyBuilder response(HttpStatus status) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA,"no-cache")
                .header("X-Content-Type-Options","nosniff");
    }
}
