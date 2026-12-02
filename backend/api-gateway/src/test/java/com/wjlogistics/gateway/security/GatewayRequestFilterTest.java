package com.wjlogistics.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GatewayRequestFilterTest {

    @Test
    void shouldPreserveMissingHeader() {

        HttpHeaders headers = new HttpHeaders();

        GatewayRequestFilter.deduplicate(
                headers,
                "X-Test");

        assertNull(headers.get("X-Test"));
    }

    @Test
    void shouldPreserveSingleHeader() {

        HttpHeaders headers = new HttpHeaders();

        headers.set("X-Test", "first");

        GatewayRequestFilter.deduplicate(
                headers,
                "X-Test");

        assertEquals(
                List.of("first"),
                headers.get("X-Test"));
    }

    @Test
    void shouldDeduplicateRepeatedHeaderValues() {

        HttpHeaders headers = new HttpHeaders();

        headers.add("X-Test", "first");
        headers.add("X-Test", "second");

        GatewayRequestFilter.deduplicate(
                headers,
                "X-Test");

        assertEquals(
                List.of("first"),
                headers.get("X-Test"));
    }
}
