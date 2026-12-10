package com.wjlogistics.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoBrowserRequestPolicyTest {

    private static final String ORIGIN = "https://demo.example.com";
    private final DemoBrowserRequestPolicy policy =
            new DemoBrowserRequestPolicy(ORIGIN);

    private HttpHeaders valid() {
        var headers = new HttpHeaders();
        headers.setOrigin(ORIGIN);
        headers.set(DemoBrowserRequestPolicy.REQUEST_HEADER, "1");
        return headers;
    }

    @Test void acceptsSameOriginMutations() {
        assertTrue(policy.allows(HttpMethod.POST, valid()));
        assertTrue(policy.allows(HttpMethod.DELETE, valid()));
    }

    @Test void rejectsInvalidOrigins() {
        for (String origin : new String[]{
                "null", "http://demo.example.com",
                "https://evil.example.com", ORIGIN + ".evil.com"}) {
            var h = valid();
            h.setOrigin(origin);
            assertFalse(policy.allows(HttpMethod.POST, h));
        }
        var h = valid();
        h.remove(HttpHeaders.ORIGIN);
        assertFalse(policy.allows(HttpMethod.DELETE, h));
        h.add(HttpHeaders.ORIGIN, ORIGIN);
        h.add(HttpHeaders.ORIGIN, ORIGIN);
        assertFalse(policy.allows(HttpMethod.POST, h));
    }

    @Test void requiresExactCsrfMarker() {
        var h = valid();
        h.remove(DemoBrowserRequestPolicy.REQUEST_HEADER);
        assertFalse(policy.allows(HttpMethod.POST, h));
        h.set(DemoBrowserRequestPolicy.REQUEST_HEADER, "invalid");
        assertFalse(policy.allows(HttpMethod.DELETE, h));
        h.set(DemoBrowserRequestPolicy.REQUEST_HEADER, "1");
        h.add(DemoBrowserRequestPolicy.REQUEST_HEADER, "1");
        assertFalse(policy.allows(HttpMethod.POST, h));
    }

    @Test void acceptsReadWithoutOrigin() {
        assertTrue(policy.allows(HttpMethod.GET, new HttpHeaders()));
        assertTrue(policy.allows(HttpMethod.GET, valid()));
    }

    @Test void rejectsForeignReadOrigin() {
        var h = valid();
        h.setOrigin("https://evil.example.com");
        assertFalse(policy.allows(HttpMethod.GET, h));
    }

    @Test void validatesFetchMetadata() {
        var h = valid();
        for (String site : new String[]{"cross-site", "same-site", "none"}) {
            h.set("Sec-Fetch-Site", site);
            assertFalse(policy.allows(HttpMethod.POST, h));
            assertFalse(policy.allows(HttpMethod.GET, h));
        }
        h.set("Sec-Fetch-Site", "same-origin");
        assertTrue(policy.allows(HttpMethod.POST, h));
        h.add("Sec-Fetch-Site", "same-origin");
        assertFalse(policy.allows(HttpMethod.POST, h));
    }

    @Test void rejectsBrowserAuthorizationAndInternalKey() {
        var h = valid();
        h.setBearerAuth("synthetic-private-token");
        assertFalse(policy.allows(HttpMethod.POST, h));
        assertFalse(policy.allows(HttpMethod.GET, h));
        h.remove(HttpHeaders.AUTHORIZATION);
        h.set("X-WJ-Demo-Internal-Key", "synthetic");
        assertFalse(policy.allows(HttpMethod.DELETE, h));
    }

    @Test void rejectsUnsupportedMethods() {
        for (var method : new HttpMethod[]{
                HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.OPTIONS,
                HttpMethod.HEAD, HttpMethod.TRACE, null}) {
            assertFalse(policy.allows(method, valid()));
        }
    }

    @Test void validatesConfiguredOrigin() {
        for (String origin : new String[]{
                null, "", "http://demo.example.com", "https://",
                ORIGIN + "/", ORIGIN + "?x=1", ORIGIN + ":443",
                ORIGIN + ":0", ORIGIN + ":65536",
                "https://user@demo.example.com"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new DemoBrowserRequestPolicy(origin));
        }
        assertNotNull(new DemoBrowserRequestPolicy("https://localhost:8443"));
    }

    @Test void rejectsMissingHeaders() {
        assertFalse(policy.allows(HttpMethod.POST, null));
    }
}
