package com.wjlogistics.backend.shared.security.jwt;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class RsaIntegrationTestSupport {

    @DynamicPropertySource
    static void registerRsaProperties(
            DynamicPropertyRegistry registry
    ) {

        RsaTestKeySupport.registerProperties(registry);
    }
}
