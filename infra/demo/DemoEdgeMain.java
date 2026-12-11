import com.wjlogistics.gateway.security.DemoEdgeServer;
import com.wjlogistics.gateway.security.DemoBrowserRequestPolicy;

import java.net.URI;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;

/** Standalone entrypoint; never launches the private gateway. */
public final class DemoEdgeMain {

    private static final String SESSION_PATH =
            "/api/demo/v1/session";

    private static void require(boolean condition) {
        if (!condition)
            throw new IllegalStateException("Demo edge probe failed");
    }

    private static void probe(int port) throws Exception {

        try (var client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .proxy(ProxySelector.of(null))
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build()) {

            String base = "http://127.0.0.1:" + port;

            var response = client.send(
                    HttpRequest.newBuilder(
                            URI.create(base + SESSION_PATH))
                            .timeout(Duration.ofSeconds(3))
                            .GET().build(),
                    HttpResponse.BodyHandlers.discarding());

            require(response.statusCode() == 401);

            require("no-store".equals(
                    response.headers()
                            .firstValue("Cache-Control")
                            .orElse("")));

            require(response.headers()
                    .firstValue("Set-Cookie").isEmpty());

            for (String path : new String[]{
                    "/api/v1/auth/login",
                    "/api/v1/vehicles",
                    "/actuator/health",
                    "/internal/demo/ready"}) {

                var denied = client.send(
                        HttpRequest.newBuilder(
                                URI.create(base + path))
                                .timeout(Duration.ofSeconds(3))
                                .GET().build(),
                        HttpResponse.BodyHandlers.discarding());

                require(denied.statusCode() == 404);
            }

            System.out.println("WJ: DEMO_EDGE_PROBE_PASSED");
        }
    }

    private static void launch(
            String origin, int port, boolean probeMode)
            throws Exception {

        var server = DemoEdgeServer.start(origin, port);

        Thread shutdown = new Thread(() -> {
            try {
                server.close();
                System.out.println("WJ: DEMO_EDGE_STOPPED");
            } catch (RuntimeException exception) {
                System.err.println("WJ: DEMO_EDGE_SHUTDOWN_FAILED");
            }
        }, "wj-demo-edge-shutdown");

        try {
            Runtime.getRuntime().addShutdownHook(shutdown);
        } catch (RuntimeException exception) {
            server.close();
            throw exception;
        }

        require(server.address().getAddress().isLoopbackAddress());

        System.out.println(
                "WJ: DEMO_EDGE_LISTENING: " + server.port());

        if (probeMode) {
            probe(server.port());
            return;
        }

        new CountDownLatch(1).await();
    }

    public static void main(String[] args) {

        try {
            if (args.length == 2 && "check".equals(args[0])) {
                if (!args[1].matches("[1-9][0-9]{0,4}"))
                    throw new IllegalArgumentException();

                int checkPort = Integer.parseInt(args[1]);

                if (checkPort > 65535)
                    throw new IllegalArgumentException();

                probe(checkPort);
                System.exit(0);
                return;
            }

            if (args.length != 3)
                throw new IllegalArgumentException();

            boolean probeMode = "probe".equals(args[0]);

            if (!probeMode && !"serve".equals(args[0]))
                throw new IllegalArgumentException();

            String origin = args[1];

            new DemoBrowserRequestPolicy(origin);

            if (!args[2].matches("0|[1-9][0-9]{0,4}"))
                throw new IllegalArgumentException();

            int port = Integer.parseInt(args[2]);

            if (port > 65535
                    || (probeMode && port != 0)
                    || (!probeMode && port == 0))
                throw new IllegalArgumentException();

            launch(origin, port, probeMode);

            System.exit(0);

        } catch (IllegalArgumentException exception) {

            System.err.println(
                    "WJ: DEMO_EDGE_INVALID_CONFIGURATION");

            System.exit(2);

        } catch (Exception exception) {

            System.err.println(
                    "WJ: DEMO_EDGE_PROCESS_FAILED: "
                            + exception.getClass().getSimpleName());

            System.exit(1);
        }
    }
}
