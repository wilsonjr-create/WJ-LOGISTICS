package com.wjlogistics.demo.http;

import com.wjlogistics.backend.identity.demo.application.DemoSessionService;

import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.boot.web.servlet.ServletRegistrationBean;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.net.InetAddress;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Dedicated HTTP server for the isolated demo session API.
 *
 * No private application bootstrap, component scanning,
 * JPA auto-configuration or automatic Flyway migrations.
 *
 * Intended to operate behind a trusted HTTPS gateway.
 */
public final class DemoHttpServer implements AutoCloseable {

    private final AnnotationConfigServletWebServerApplicationContext context;

    private DemoHttpServer(
            AnnotationConfigServletWebServerApplicationContext context
    ) {

        this.context = context;
    }

    public static DemoHttpServer start(
            DemoSessionService sessions,
            BooleanSupplier readiness,
            InetAddress bindAddress,
            int port
    ) {

        Objects.requireNonNull(
                sessions, "Demo session service is required");

        Objects.requireNonNull(
                readiness, "Readiness check is required");

        Objects.requireNonNull(
                bindAddress, "Bind address is required");

        if (port < 0 || port > 65535) {

            throw new IllegalArgumentException(
                    "Invalid HTTP port");
        }

        var context =
                new AnnotationConfigServletWebServerApplicationContext();

        try {

            var factory =
                    new TomcatServletWebServerFactory(port);

            factory.setAddress(bindAddress);

            factory.addConnectorCustomizers(connector -> {

                connector.setProperty("maxThreads", "32");

                connector.setProperty("minSpareThreads", "4");

                connector.setProperty("maxConnections", "128");

                connector.setProperty("acceptCount", "32");

                connector.setProperty(
                        "connectionTimeout", "10000"
                );
            });

            context.registerBean(
                    TomcatServletWebServerFactory.class,
                    () -> factory
            );

            context.registerBean(
                    DemoSessionService.class,
                    () -> sessions
            );

            context.registerBean(
                    BooleanSupplier.class,
                    () -> readiness
            );

            context.register(
                    DemoMvcConfiguration.class,
                    DemoSessionController.class,
                    DemoReadinessController.class
            );

            context.registerBean(
                    "demoDispatcherRegistration",
                    ServletRegistrationBean.class,
                    () -> {

                        var dispatcher =
                                new DispatcherServlet(context);

                        var registration =
                                new ServletRegistrationBean<>(
                                        dispatcher, "/"
                                );

                        registration.setName("demoDispatcher");
                        registration.setLoadOnStartup(1);

                        return registration;
                    }
            );

            context.refresh();

            var server = context.getWebServer();

            if (server == null || server.getPort() <= 0) {

                throw new IllegalStateException(
                        "Demo HTTP server unavailable");
            }

            return new DemoHttpServer(context);

        } catch (RuntimeException exception) {

            try {
                context.close();

            } catch (RuntimeException cleanupFailure) {

                exception.addSuppressed(cleanupFailure);
            }

            throw exception;
        }
    }

    public int port() {

        if (!context.isActive()) {

            throw new IllegalStateException(
                    "Demo HTTP server is closed");
        }

        return Objects.requireNonNull(
                context.getWebServer()
        ).getPort();
    }

    @Override
    public void close() {

        context.close();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class DemoMvcConfiguration {

        // MVC infrastructure only.
        // Every application component is explicitly registered.
    }
}
