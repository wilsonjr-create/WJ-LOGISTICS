import com.wjlogistics.gateway.security.DemoEdgeServer;
import com.wjlogistics.gateway.security.DemoBrowserRequestPolicy;

import java.net.URI;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.SSLContext;

/** Independent demo edge launcher with explicit TLS modes. */
public final class DemoEdgeMain {

    private static final String SESSION_PATH =
            "/api/demo/v1/session";

    private static void require(boolean condition) {
        if (!condition)
            throw new IllegalStateException("Demo edge verification failed");
    }

    private static int port(String value, boolean ephemeral) {

        if (!value.matches("0|[1-9][0-9]{0,4}"))
            throw new IllegalArgumentException();

        int result = Integer.parseInt(value);

        if (result > 65535
                || (ephemeral && result != 0)
                || (!ephemeral && result == 0))
            throw new IllegalArgumentException();

        return result;
    }

    private static void validateFile(Path path, long limit)
            throws Exception {

        if (!Files.isRegularFile(path)
                || Files.size(path) < 1
                || Files.size(path) > limit)
            throw new IllegalArgumentException();
    }

    private static KeyManagerFactory loadKeys(
            Path identity, Path passwordFile) throws Exception {

        validateFile(identity, 1048576);
        validateFile(passwordFile, 64);

        byte[] raw;

        try (var input = Files.newInputStream(passwordFile)) {
            raw = input.readNBytes(65);
        }

        char[] password = new char[64];

        try {
            if (raw.length != 64)
                throw new IllegalArgumentException();

            for (int i = 0; i < raw.length; i++) {

                char value = (char) raw[i];

                if (!((value >= '0' && value <= '9')
                        || (value >= 'a' && value <= 'f')))
                    throw new IllegalArgumentException();

                password[i] = value;
            }

            var store = KeyStore.getInstance("PKCS12");

            try (var input = Files.newInputStream(identity)) {
                store.load(input, password);
            }

            if (store.size() != 1)
                throw new IllegalArgumentException();

            String alias = store.aliases().nextElement();

            if (!store.entryInstanceOf(
                    alias, KeyStore.PrivateKeyEntry.class))
                throw new IllegalArgumentException();

            var chain = store.getCertificateChain(alias);

            if (chain == null || chain.length == 0)
                throw new IllegalArgumentException();

            for (var certificate : chain) {
                ((X509Certificate) certificate).checkValidity();
            }

            var keys = KeyManagerFactory.getInstance(
                    KeyManagerFactory.getDefaultAlgorithm());

            keys.init(store, password);

            return keys;

        } finally {
            Arrays.fill(raw, (byte) 0);
            Arrays.fill(password, '\0');
        }
    }

    private static SSLContext loadTrust(Path certificateFile)
            throws Exception {

        validateFile(certificateFile, 65536);

        X509Certificate certificate;

        try (var input = Files.newInputStream(certificateFile)) {

            certificate = (X509Certificate)
                    CertificateFactory.getInstance("X.509")
                            .generateCertificate(input);
        }

        certificate.checkValidity();

        var trust = KeyStore.getInstance("PKCS12");
        trust.load(null, null);
        trust.setCertificateEntry("demo-edge-trust", certificate);

        var managers = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());

        managers.init(trust);

        var context = SSLContext.getInstance("TLS");
        context.init(null, managers.getTrustManagers(), null);

        return context;
    }

    private static void probe(int port, SSLContext trust)
            throws Exception {

        var builder = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .proxy(ProxySelector.of(null))
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER);

        if (trust != null)
            builder.sslContext(trust);

        try (var client = builder.build()) {

            String base = (trust == null ? "http" : "https")
                    + "://127.0.0.1:" + port;

            var response = client.send(
                    HttpRequest.newBuilder(
                            URI.create(base + SESSION_PATH))
                            .timeout(Duration.ofSeconds(4))
                            .GET().build(),
                    HttpResponse.BodyHandlers.discarding());

            require(response.statusCode() == 401);

            require("no-store".equals(
                    response.headers()
                            .firstValue("Cache-Control")
                            .orElse("")));

            require(response.headers()
                    .firstValue("Set-Cookie").isEmpty());

            if (trust != null) {

                String protocol = response.sslSession()
                        .orElseThrow().getProtocol();

                require("TLSv1.3".equals(protocol)
                        || "TLSv1.2".equals(protocol));

                System.out.println("WJ: DEMO_EDGE_TLS: " + protocol);
            }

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
            String origin, int port, boolean probeMode,
            KeyManagerFactory keys, SSLContext trust, Path frontend)
            throws Exception {

        var server = keys == null
                ? DemoEdgeServer.start(origin, port)
                : DemoEdgeServer.startHttps(origin, port, keys, frontend);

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

        System.out.println("WJ: DEMO_EDGE_LISTENING: " + server.port());

        System.out.println("WJ: DEMO_EDGE_TRANSPORT: "
                + (keys == null ? "HTTP" : "HTTPS"));

        if (probeMode) {
            probe(server.port(), trust);
            return;
        }

        new CountDownLatch(1).await();
    }

    public static void main(String[] args) {

        try {
            if (args.length == 0)
                throw new IllegalArgumentException();

            switch (args[0]) {

                case "check" -> {
                    if (args.length != 2)
                        throw new IllegalArgumentException();

                    probe(port(args[1], false), null);
                }

                case "check-https" -> {
                    if (args.length != 3)
                        throw new IllegalArgumentException();

                    probe(port(args[1], false),
                            loadTrust(Path.of(args[2])));
                }

                case "probe", "serve" -> {
                    if (args.length != 3)
                        throw new IllegalArgumentException();

                    boolean probeMode = "probe".equals(args[0]);

                    new DemoBrowserRequestPolicy(args[1]);

                    launch(args[1], port(args[2], probeMode),
                            probeMode, null, null, null);
                }

                case "probe-https", "serve-https" -> {

                    boolean probeMode =
                            "probe-https".equals(args[0]);

                    if (args.length != (probeMode ? 6 : 5))
                        throw new IllegalArgumentException();

                    new DemoBrowserRequestPolicy(args[1]);

                    int listenPort = port(args[2], probeMode);

                    SSLContext trust = probeMode
                            ? loadTrust(Path.of(args[5]))
                            : null;

                    var keys = loadKeys(
                            Path.of(args[3]), Path.of(args[4]));

                    launch(args[1], listenPort,
                            probeMode, keys, trust, null);
                }

                case "serve-frontend-https" -> {
                    if (args.length != 6)
                        throw new IllegalArgumentException();

                    new DemoBrowserRequestPolicy(args[1]);
                    var keys = loadKeys(Path.of(args[3]), Path.of(args[4]));
                    launch(args[1], port(args[2], false), false,
                            keys, null, Path.of(args[5]));
                }

                default -> throw new IllegalArgumentException();
            }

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
