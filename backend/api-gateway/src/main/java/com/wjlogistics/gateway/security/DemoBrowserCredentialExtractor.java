package com.wjlogistics.gateway.security;

import java.util.Optional;
import org.springframework.http.HttpHeaders;

public final class DemoBrowserCredentialExtractor {

    public Optional<String> extract(HttpHeaders headers) {
        if (headers == null
                || headers.containsHeader(HttpHeaders.AUTHORIZATION)
                || headers.containsHeader("X-WJ-Demo-Internal-Key")) {
            throw invalid();
        }

        String credential = null;

        for (String line : headers.getOrEmpty(HttpHeaders.COOKIE)) {
            if (line == null || line.contains("\r")
                    || line.contains("\n") || line.contains(",")) {
                throw invalid();
            }

            for (String part : line.split(";", -1)) {
                String pair = part.replaceFirst("^[ \\t]+", "");
                int separator = pair.indexOf('=');

                if (separator <= 0) {
                    throw invalid();
                }

                String name = pair.substring(0, separator);
                if (!name.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+")) {
                    throw invalid();
                }

                if (!DemoSessionCookieFactory.COOKIE_NAME.equals(name)) {
                    continue;
                }

                String value = pair.substring(separator + 1);

                if (credential != null
                        || !value.matches("wj_demo_[A-Za-z0-9_-]{43}")) {
                    throw invalid();
                }

                credential = value;
            }
        }

        return Optional.ofNullable(credential);
    }

    private IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid demo cookie");
    }
}
