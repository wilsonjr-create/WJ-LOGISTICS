package com.wjlogistics.backend.shared.security.http;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Configuration(proxyBeanMethods = false)
public class BrowserSecurityConfiguration {

    @Bean
    public CookieCsrfTokenRepository csrfTokenRepository() {

        var repository = new CookieCsrfTokenRepository();

        repository.setCookieName("__Host-wj_csrf");

        repository.setCookieCustomizer(cookie -> cookie
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .path("/")
        );

        return repository;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${wjlogistics.security.cors.allowed-origins:https://localhost:5173}")
            String configuredOrigins
    ) {

        List<String> origins = Arrays.stream(
                        configuredOrigins.split(",", -1)
                )
                .map(origin -> Objects.requireNonNull(origin).trim())
                .map(BrowserSecurityConfiguration::validateOrigin)
                .distinct()
                .toList();

        var configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(origins);

        configuration.setAllowedMethods(
                List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        );

        configuration.setAllowedHeaders(
                List.of("Authorization", "Content-Type", "X-XSRF-TOKEN")
        );

        configuration.setAllowCredentials(true);
        configuration.setMaxAge(600L);

        var source = new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/api/**", configuration);

        return source;
    }

    private static String validateOrigin(String origin) {

        URI uri = URI.create(origin);

        if (!"https".equals(uri.getScheme())
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null
                || !uri.getRawPath().isEmpty()
                || origin.contains("*")
                || uri.getPort() > 65535
                || uri.getPort() == 0) {

            throw new IllegalArgumentException(
                    "CORS requires explicit HTTPS origins"
            );
        }

        return origin;
    }
}
