package com.wjlogistics.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class DemoBrowserCredentialExtractorTest {

    private static final String NAME = "__Host-wj_demo";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String PAIR = NAME + "=" + TOKEN;

    private final DemoBrowserCredentialExtractor extractor =
            new DemoBrowserCredentialExtractor();

    private HttpHeaders headers(String... lines) {
        var h = new HttpHeaders();
        for (String line : lines) h.add(HttpHeaders.COOKIE, line);
        return h;
    }

    private void rejected(HttpHeaders h) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> extractor.extract(h));
        assertEquals("Invalid demo cookie", error.getMessage());
    }

    @Test void acceptsValidCredential() {
        assertEquals(Optional.of(TOKEN), extractor.extract(headers(PAIR)));
    }

    @Test void acceptsMissingCookie() {
        assertTrue(extractor.extract(headers()).isEmpty());
    }

    @Test void ignoresUnrelatedCookies() {
        assertTrue(extractor.extract(headers("theme=dark")).isEmpty());
        assertEquals(Optional.of(TOKEN),
                extractor.extract(headers("theme=dark; " + PAIR)));
    }

    @Test void acceptsSeparateCookieHeaders() {
        assertEquals(Optional.of(TOKEN),
                extractor.extract(headers("theme=dark", PAIR)));
    }

    @Test void rejectsIdenticalDuplicates() {
        rejected(headers(PAIR + "; " + PAIR));
    }

    @Test void rejectsDifferentDuplicates() {
        rejected(headers(PAIR + "; " + NAME + "=wj_demo_" + "B".repeat(43)));
    }

    @Test void rejectsDuplicatesAcrossHeaders() {
        rejected(headers(PAIR, PAIR));
    }

    @Test void rejectsMalformedCredentials() {
        for (String token : new String[]{"", "short", "private.jwt.token",
                TOKEN + "A", TOKEN.substring(1)}) {
            rejected(headers(NAME + "=" + token));
        }
    }

    @Test void rejectsQuotedCredentials() {
        rejected(headers(NAME + "=\"" + TOKEN + "\""));
    }

    @Test void rejectsEncodedCredentials() {
        rejected(headers(NAME + "=%77" + TOKEN.substring(1)));
    }

    @Test void rejectsCredentialWhitespace() {
        rejected(headers(PAIR + " "));
        rejected(headers(NAME + "= " + TOKEN));
        rejected(headers(NAME + " =" + TOKEN));
    }

    @Test void rejectsMalformedPairs() {
        rejected(headers(NAME));
        rejected(headers("=" + TOKEN));
        rejected(headers(PAIR + ";"));
        rejected(headers("invalid name=value"));
    }

    @Test void rejectsAmbiguousSeparators() {
        rejected(headers(PAIR + ", " + PAIR));
        rejected(headers(PAIR + "\r\n"));
        rejected(headers(PAIR + "\n"));
    }

    @Test void rejectsAuthorizationHeader() {
        var h = headers(PAIR);
        h.setBearerAuth("synthetic-private-token");
        rejected(h);
    }

    @Test void rejectsInternalKeyHeader() {
        var h = headers(PAIR);
        h.set("X-WJ-Demo-Internal-Key", "synthetic");
        rejected(h);
    }

    @Test void rejectsMissingHeaders() {
        rejected(null);
    }
}
