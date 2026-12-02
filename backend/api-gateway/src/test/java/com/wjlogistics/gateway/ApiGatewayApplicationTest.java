package com.wjlogistics.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import static org.mockito.Mockito.*;

class ApiGatewayApplicationTest {

    @Test
    void shouldDelegateToSpringApplication() {

        String[] args = {"--server.port=0"};

        ConfigurableApplicationContext context =
                mock(ConfigurableApplicationContext.class);

        try (var spring = mockStatic(SpringApplication.class)) {

            spring.when(() -> SpringApplication.run(
                            ApiGatewayApplication.class,
                            args))
                    .thenReturn(context);

            ApiGatewayApplication.main(args);

            spring.verify(() -> SpringApplication.run(
                    ApiGatewayApplication.class,
                    args));
        }
    }
}
