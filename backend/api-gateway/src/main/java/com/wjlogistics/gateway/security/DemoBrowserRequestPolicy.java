package com.wjlogistics.gateway.security;

import java.net.URI;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

public final class DemoBrowserRequestPolicy {

    public static final String REQUEST_HEADER = "X-WJ-Demo-Request";
    private final String origin;

    public DemoBrowserRequestPolicy(String origin) {
        if (origin == null) {
            throw new IllegalArgumentException("Missing demo origin");
        }

        URI uri = URI.create(origin);
        String host = uri.getHost();
        int port = uri.getPort();

        if (!"https".equals(uri.getScheme()) || host == null
                || port == 0 || port == 443 || port > 65535) {
            throw new IllegalArgumentException("Invalid demo origin");
        }

        String canonical = "https://" + host.toLowerCase(Locale.ROOT)
                + (port == -1 ? "" : ":" + port);

        if (!canonical.equals(origin)) {
            throw new IllegalArgumentException("Invalid demo origin");
        }

        this.origin = origin;
    }

    public boolean allows(HttpMethod method, HttpHeaders headers) {
        if (headers == null
                || headers.get(HttpHeaders.AUTHORIZATION) != null
                || headers.get("X-WJ-Demo-Internal-Key") != null) {
            return false;
        }

        if (headers.get("Sec-Fetch-Site") != null
                && !exactly(headers, "Sec-Fetch-Site", "same-origin")) {
            return false;
        }

        if (HttpMethod.GET.equals(method)) {
            return headers.get(HttpHeaders.ORIGIN) == null
                    || exactly(headers, HttpHeaders.ORIGIN, origin);
        }

        if (HttpMethod.POST.equals(method)
                || HttpMethod.DELETE.equals(method)) {
            return exactly(headers, HttpHeaders.ORIGIN, origin)
                    && exactly(headers, REQUEST_HEADER, "1");
        }

        return false;
    }

    private boolean exactly(HttpHeaders headers, String name, String value) {
        var values = headers.get(name);
        return values != null && values.size() == 1
                && value.equals(values.getFirst());
    }
}
