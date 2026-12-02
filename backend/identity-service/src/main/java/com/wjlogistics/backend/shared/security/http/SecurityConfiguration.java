package com.wjlogistics.backend.shared.security.http;

import jakarta.servlet.DispatcherType;
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpMethod;

import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfiguration {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtDecoder jwtDecoder,
            CookieCsrfTokenRepository csrfTokenRepository,
            CorsConfigurationSource corsConfigurationSource
    ) throws Exception {

        http
                .cors(cors -> cors
                        .configurationSource(corsConfigurationSource)
                )

                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .requireCsrfProtectionMatcher(
                                new AndRequestMatcher(
                                        CsrfFilter.DEFAULT_CSRF_MATCHER,
                                        PathPatternRequestMatcher.withDefaults()
                                                .matcher("/api/v1/auth/**")
                                )
                        )
                )

                .formLogin(configurer -> configurer.disable())

                .httpBasic(configurer -> configurer.disable())

                .logout(configurer -> configurer.disable())

                .requestCache(configurer -> configurer.disable())

                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .headers(Customizer.withDefaults())

                .authorizeHttpRequests(authorize -> authorize

                        .requestMatchers(
                                new AndRequestMatcher(
                                        new DispatcherTypeRequestMatcher(
                                                DispatcherType.ERROR
                                        ),
                                        PathPatternRequestMatcher.withDefaults()
                                                .matcher("/error")
                                )
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/auth/csrf"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/logout"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/actuator/health",
                                "/api/v1/system/info"
                        ).authenticated()

                        .anyRequest().denyAll()
                )

                .oauth2ResourceServer(resourceServer ->
                        resourceServer.jwt(jwt ->
                                jwt.decoder(jwtDecoder)
                        )
                );

        return http.build();
    }
}
