package com.wjlogistics.gateway.security;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoSessionMetadataDecoderTest {

    private static final String ID = "12345678-1234-1234-1234-123456789abc";
    private static final String JSON = """
            {"workspaceId":"%s",
            "createdAt":"2026-01-01T12:00:00Z",
            "expiresAt":"2026-01-01T12:30:00Z"}
            """.formatted(ID);

    private final DemoSessionMetadataDecoder decoder =
            new DemoSessionMetadataDecoder(Clock.fixed(
                    Instant.parse("2026-01-01T12:15:00Z"), ZoneOffset.UTC));

    private ResponseEntity<?> decode(String json) {
        return decoder.decode(json.getBytes(StandardCharsets.UTF_8));
    }

    private void reject(String json) {
        rejected(decode(json));
    }

    private void rejected(ResponseEntity<?> response) {
        assertEquals(HttpStatus.BAD_GATEWAY,response.getStatusCode());
        assertEquals(Map.of("error","invalid_demo_response"),response.getBody());
        assertEquals("no-store",response.getHeaders().getCacheControl());
        assertNull(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
    }

    @Test void acceptsActiveSession() {
        var result = decode(JSON);
        assertEquals(HttpStatus.OK,result.getStatusCode());
        assertEquals(new DemoAdmissionResponseFactory.SessionMetadata(
                ID,"2026-01-01T12:00:00Z","2026-01-01T12:30:00Z"),result.getBody());
        assertNull(result.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertEquals("no-store",result.getHeaders().getCacheControl());
    }

    @Test void rejectsExpiredSession() {
        reject(JSON.replace("12:00:00Z","11:45:00Z")
                .replace("12:30:00Z","12:15:00Z"));
    }

    @Test void rejectsFutureSession() {
        reject(JSON.replace("12:00:00Z","12:20:00Z")
                .replace("12:30:00Z","12:50:00Z"));
    }

    @Test void rejectsInvalidDurationAndWorkspace() {
        reject(JSON.replace("12:30:00Z","13:00:00Z"));
        reject(JSON.replace(ID,"invalid"));
    }

    @Test void rejectsCredentialExposure() {
        reject(JSON.replace("{","{\"credential\":\"secret\","));
    }

    @Test void rejectsDuplicateAndUnknownFields() {
        reject(JSON.replace("{","{\"workspaceId\":\"" + ID + "\","));
        reject(JSON.replace("workspaceId","unknown"));
    }

    @Test void rejectsInvalidTypesAndTrailingJson() {
        reject(JSON.replace("\"" + ID + "\"","123"));
        reject(JSON + "{}");
        reject("[]");
        reject("null");
    }

    @Test void rejectsEmptyAndOversizedBody() {
        rejected(decoder.decode(null));
        rejected(decoder.decode(new byte[0]));
        reject("x".repeat(4097));
    }

    @Test void rejectsMalformedJsonAndEncoding() {
        reject("{broken");
        rejected(decoder.decode(new byte[]{(byte)0xC3,(byte)0x28}));
    }

    @Test void constructsDefaultDecoder() {
        assertNotNull(new DemoSessionMetadataDecoder());
    }
}
