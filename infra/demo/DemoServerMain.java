import com.wjlogistics.backend.identity.demo.infrastructure.DemoRuntime;
import com.wjlogistics.demo.http.DemoHttpServer;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.time.Duration;

import java.util.concurrent.CountDownLatch;

/**
 * Standalone entrypoint for the isolated demonstration container.
 *
 * Does not launch the private Spring Boot application.
 * Does not execute Flyway or use database owner credentials.
 */
public final class DemoServerMain {

    private static final int PORT = 8082;

    private static final Path DATABASE_SECRET =
            Path.of("/run/secrets/demo_db_password");

    private static final String SESSION_PATH =
            "/api/demo/v1/session";

    private static void require(
            boolean condition,
            String message
    ) {

        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static void serve() throws Exception {

        String password = Files.readString(
                DATABASE_SECRET,
                StandardCharsets.US_ASCII
        ).strip();

        require(
                password.matches("[a-f0-9]{64}"),
                "Invalid database secret"
        );

        try (
                var runtime = DemoRuntime.open(password);
                var server = DemoHttpServer.start(
                        runtime.sessions(),
                        runtime::isReady,
                        InetAddress.getByName("0.0.0.0"),
                        PORT
                )
        ) {

            require(
                    server.port() == PORT,
                    "Unexpected demo HTTP port"
            );

            Runtime.getRuntime().addShutdownHook(
                    new Thread(() -> {

                        try {

                            server.close();

                        } finally {

                            runtime.close();
                        }

                    }, "wj-demo-shutdown")
            );

            System.out.println(
                    "WJ: DEMO_SERVER_STARTED"
            );

            System.out.println(
                    "WJ: RESTRICTED_DATABASE_CONNECTED"
            );

            new CountDownLatch(1).await();
        }
    }

    private static HttpResponse<Void> request(
            HttpClient client,
            String method,
            String path,
            String authorization
    ) throws Exception {

        var builder = HttpRequest.newBuilder(
                URI.create(
                        "http://127.0.0.1:"
                                + PORT
                                + path
                )
        )
                .timeout(Duration.ofSeconds(3))
                .method(
                        method,
                        HttpRequest.BodyPublishers.noBody()
                );

        if (authorization != null) {

            builder.header(
                    "Authorization",
                    authorization
            );
        }

        return client.send(
                builder.build(),
                HttpResponse.BodyHandlers.discarding()
        );
    }

    private static void readinessProbe() throws Exception {

        try (var client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build()) {

            var request = HttpRequest.newBuilder(
                    URI.create(
                            "http://127.0.0.1:"
                            + PORT
                            + "/internal/demo/ready"
                    ))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();

            var response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            require(
                    "no-store".equals(
                            response.headers()
                                    .firstValue("Cache-Control")
                                    .orElse("")
                    ),
                    "Unexpected cache policy"
            );

            require(
                    "no-cache".equals(
                            response.headers()
                                    .firstValue("Pragma")
                                    .orElse("")
                    ),
                    "Unexpected pragma"
            );

            require(
                    "nosniff".equals(
                            response.headers()
                                    .firstValue("X-Content-Type-Options")
                                    .orElse("")
                    ),
                    "Unexpected security header"
            );

            if (response.statusCode() == 503
                    && "{\"status\":\"unavailable\"}"
                            .equals(response.body())) {

                System.out.println(
                        "WJ: DEMO_READINESS_UNAVAILABLE"
                );
            }

            require(
                    response.statusCode() == 200
                    && "{\"status\":\"ready\"}"
                            .equals(response.body()),
                    "Demo database is not ready"
            );

            System.out.println(
                    "WJ: DEMO_READINESS_PROBE_PASSED"
            );
        }
    }

    private static void probe() throws Exception {

        try (
                var client = HttpClient.newBuilder()
                        .connectTimeout(
                                Duration.ofSeconds(2)
                        )
                        .build()
        ) {

            var anonymous = request(
                    client, "GET", SESSION_PATH, null
            );

            require(
                    anonymous.statusCode() == 401,
                    "Unexpected anonymous response"
            );

            require(
                    "no-store".equals(
                            anonymous.headers()
                                    .firstValue("Cache-Control")
                                    .orElse("")
                    ),
                    "Unexpected cache policy"
            );

            require(
                    request(
                            client,
                            "GET",
                            SESSION_PATH,
                            "Bearer private.jwt.token"
                    ).statusCode() == 401,
                    "Private credential accepted"
            );

            require(
                    request(
                            client,
                            "POST",
                            "/api/v1/auth/login",
                            null
                    ).statusCode() == 404,
                    "Private login route exposed"
            );

            require(
                    request(
                            client,
                            "POST",
                            "/api/v1/auth/refresh",
                            null
                    ).statusCode() == 404,
                    "Private refresh route exposed"
            );

            require(
                    request(
                            client,
                            "GET",
                            "/actuator/env",
                            null
                    ).statusCode() == 404,
                    "Private environment exposed"
            );

            System.out.println(
                    "WJ: DEMO_HTTP_PROBE_PASSED"
            );
        }
    }

    public static void main(String[] args) {

        try {

            if (args.length == 0) {

                serve();

            } else if (
                    args.length == 1
                    && "probe".equals(args[0])
            ) {

                probe();

            } else if (
                    args.length == 1
                    && "readiness".equals(args[0])
            ) {

                readinessProbe();

            } else {

                throw new IllegalArgumentException(
                        "Invalid execution mode"
                );
            }

        } catch (Exception exception) {

            System.err.println(
                    "WJ: DEMO_PROCESS_FAILED: "
                            + exception.getClass()
                                    .getSimpleName()
            );

            System.exit(1);
        }
    }
}
