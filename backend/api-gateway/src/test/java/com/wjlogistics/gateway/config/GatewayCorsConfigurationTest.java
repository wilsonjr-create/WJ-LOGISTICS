package com.wjlogistics.gateway.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GatewayCorsConfigurationTest {

    @Test
    void shouldAcceptExplicitHttpsOrigins() {

        assertEquals(
                List.of(
                        "https://localhost:5173",
                        "https://app.example.test"),
                GatewayCorsConfiguration.parseOrigins(
                        "https://localhost:5173,"
                                + " https://app.example.test,"
                                + "https://localhost:5173"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ",
            "*",
            "https://*.example.test",
            "http://localhost:5173",
            "ftp://example.test",
            "https://",
            "https://user@example.test",
            "https://example.test/path",
            "https://example.test?query=value",
            "https://example.test#fragment",
            "https://example.test:0",
            "https://example.test:65536",
            "https://example.test,",
            "https://example.test, ,https://other.test"
    })
    void shouldRejectInvalidOrigins(String origin) {

        assertThrows(
                IllegalArgumentException.class,
                () -> GatewayCorsConfiguration
                        .parseOrigins(origin));
    }
}
