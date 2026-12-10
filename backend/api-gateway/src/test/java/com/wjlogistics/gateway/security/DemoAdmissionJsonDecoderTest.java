package com.wjlogistics.gateway.security;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoAdmissionJsonDecoderTest {

    private static final String ID =
            "12345678-1234-1234-1234-123456789abc";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final Instant NOW =
            Instant.parse("2026-01-01T12:00:00Z");

    private static final String JSON = """
            {
              "workspaceId":"%s",
              "createdAt":"2026-01-01T12:00:00Z",
              "expiresAt":"2026-01-01T12:30:00Z",
              "credential":"%s",
              "tokenType":"Bearer"
            }
            """.formatted(ID, TOKEN);

    private final DemoAdmissionJsonDecoder decoder =
            new DemoAdmissionJsonDecoder(Clock.fixed(NOW, ZoneOffset.UTC));

    private ResponseEntity<?> decode(String json) {
        return decoder.decode(json.getBytes(StandardCharsets.UTF_8));
    }

    private void rejected(ResponseEntity<?> result) {
        assertEquals(HttpStatus.BAD_GATEWAY, result.getStatusCode());
        assertEquals(Map.of("error", "invalid_demo_response"), result.getBody());
        assertEquals("no-store", result.getHeaders().getCacheControl());
        assertNull(result.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertFalse(result.getBody().toString().contains(TOKEN));
    }

    private void reject(String json) {
        rejected(decode(json));
    }

    @Test void acceptsValidAdmission() {
        var response = decode(JSON);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(new DemoAdmissionResponseFactory.SessionMetadata(
                ID, NOW.toString(), NOW.plusSeconds(1800).toString()),
                response.getBody());
        assertFalse(response.getBody().toString().contains(TOKEN));
        assertTrue(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE)
                .startsWith("__Host-wj_demo=" + TOKEN + ";"));
        assertEquals("no-store", response.getHeaders().getCacheControl());
    }

    @Test void rejectsEmptyInputs() {
        rejected(decoder.decode(null));
        rejected(decoder.decode(new byte[0]));
        reject(" ");
    }

    @Test void enforcesBodySizeLimit() {
        byte[] bytes = JSON.getBytes(StandardCharsets.UTF_8);
        assertEquals(HttpStatus.CREATED,
                decode(JSON + " ".repeat(4096 - bytes.length)).getStatusCode());
        reject(JSON + " ".repeat(4097 - bytes.length));
    }

    @Test void rejectsInvalidRoot() {
        for (String value : new String[]{"null","[]","true","123","{}"}) {
            reject(value);
        }
    }

    @Test void rejectsDuplicateCredential() {
        reject(JSON.replace("\"tokenType\"",
                "\"credential\":\"" + TOKEN + "\",\"tokenType\""));
    }

    @Test void rejectsConflictingDuplicate() {
        reject(JSON.replace("\"tokenType\"",
                "\"credential\":\"different\",\"tokenType\""));
    }

    @Test void rejectsTrailingTokens() {
        reject(JSON + "{}");
        reject(JSON + "null");
        reject(JSON + "garbage");
    }

    @Test void rejectsMissingAndUnknownFields() {
        reject(JSON.replace("\"tokenType\":\"Bearer\"", "\"unknown\":\"Bearer\""));
        reject(JSON.replace(",\n  \"tokenType\":\"Bearer\"", ""));
        reject(JSON.replace("\"tokenType\"",
                "\"extra\":true,\"tokenType\""));
    }

    @Test void rejectsIncorrectFieldTypes() {
        for (String value : new String[]{"null","123","true","[]","{}"}) {
            reject(JSON.replace("\"Bearer\"", value));
        }
    }

    @Test void rejectsMalformedJsonAndUtf8() {
        reject(JSON.substring(0, JSON.lastIndexOf('}')));
        rejected(decoder.decode(new byte[]{(byte)0xC3, (byte)0x28}));
    }

    @Test void rejectsInvalidSessionMetadata() {
        reject(JSON.replace(ID, "invalid"));
        reject(JSON.replace(TOKEN, "private.jwt.token"));
        reject(JSON.replace("Bearer", "Basic"));
        reject(JSON.replace("12:30:00Z", "13:30:00Z"));
    }

    @Test void supportsDefaultClockConstruction() {
        assertNotNull(new DemoAdmissionJsonDecoder());
    }
}
