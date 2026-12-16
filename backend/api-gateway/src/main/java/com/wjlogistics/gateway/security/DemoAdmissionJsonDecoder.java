package com.wjlogistics.gateway.security;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.List;
import org.springframework.http.*;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

public final class DemoAdmissionJsonDecoder {

    private static final int MAX_BYTES = 4096;
    private static final List<String> FIELDS = List.of(
            "workspaceId", "createdAt", "expiresAt",
            "credential", "tokenType");

    private final JsonMapper mapper = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private final DemoAdmissionResponseFactory responses;

    public DemoAdmissionJsonDecoder() {
        this(Clock.systemUTC());
    }

    DemoAdmissionJsonDecoder(Clock clock) {
        responses = new DemoAdmissionResponseFactory(clock);
    }

    public ResponseEntity<?> decode(byte[] body) {
        if (body == null || body.length == 0 || body.length > MAX_BYTES) {
            return invalid();
        }

        try {
            String json = StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(body)).toString();

            JsonNode root = mapper.readTree(json);

            if (root == null || !root.isObject()
                    || root.size() != FIELDS.size()) {
                return invalid();
            }

            for (String field : FIELDS) {
                JsonNode value = root.get(field);
                if (value == null || !value.isString()) {
                    return invalid();
                }
            }

            return responses.create(
                    root.get("workspaceId").asString(),
                    root.get("createdAt").asString(),
                    root.get("expiresAt").asString(),
                    root.get("credential").asString(),
                    root.get("tokenType").asString());

        } catch (CharacterCodingException | RuntimeException e) {
            return invalid();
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
