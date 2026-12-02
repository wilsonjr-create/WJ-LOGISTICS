package com.wjlogistics.backend.shared.security.jwt;

import org.springframework.boot.context.properties.EnableConfigurationProperties;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RsaKeyProperties.class)
public class RsaKeyConfiguration {

    @Bean
    public RsaKeyProvider rsaKeyProvider(
            RsaKeyProperties properties
    ) {

        return RsaKeyProvider.fromPemFiles(
                properties.privateKeyFile(),
                properties.publicKeyFile()
        );
    }
}
