package com.wjlogistics.backend.shared.security.jwt;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class PublicKeyConfiguration {

    @Bean
    public RsaPublicKeyProvider rsaPublicKeyProvider(
            @Value("${wjlogistics.security.jwt.public-key-path}")
            String publicKeyPath
    ) {

        return RsaPublicKeyProvider.fromPemFile(
                Path.of(publicKeyPath).normalize());
    }
}
