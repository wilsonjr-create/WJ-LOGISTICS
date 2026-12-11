package com.wjlogistics.gateway.security;

import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class DemoEdgeHttpsTest {

    private static final String ORIGIN = "https://localhost";
    private static final String PATH = DemoBrowserRoutes.PATH;

    @TempDir
    static Path temp;

    private static KeyManagerFactory keys;
    private static SSLContext trusted;

    @BeforeAll
    static void prepareIndependentCertificate() throws Exception {

        Path store = temp.resolve("edge-test.p12");

        String password = "fixture-only-password";

        Path keytool = Path.of(System.getProperty("java.home"),
                "bin", "keytool");

        if (!Files.exists(keytool))
            keytool = keytool.resolveSibling("keytool.exe");

        var process = new ProcessBuilder(
                keytool.toString(),
                "-genkeypair",
                "-alias", "demo-edge",
                "-keyalg", "RSA",
                "-keysize", "2048",
                "-sigalg", "SHA256withRSA",
                "-dname", "CN=localhost",
                "-ext", "SAN=dns:localhost,ip:127.0.0.1",
                "-ext", "EKU=serverAuth",
                "-validity", "2",
                "-storetype", "PKCS12",
                "-keystore", store.toString(),
                "-storepass", password,
                "-keypass", password,
                "-noprompt")
                .redirectErrorStream(true)
                .redirectOutput(temp.resolve("keytool.log").toFile())
                .start();

        try {
            assertTrue(process.waitFor(20, TimeUnit.SECONDS),
                    "Test certificate generation timed out");

            assertEquals(0, process.exitValue());

        } finally {
            if (process.isAlive())
                process.destroyForcibly();
        }

        var identity = KeyStore.getInstance("PKCS12");

        try (var input = Files.newInputStream(store)) {
            identity.load(input, password.toCharArray());
        }

        keys = KeyManagerFactory.getInstance(
                KeyManagerFactory.getDefaultAlgorithm());

        keys.init(identity, password.toCharArray());

        var trust = KeyStore.getInstance("PKCS12");
        trust.load(null, null);

        trust.setCertificateEntry(
                "demo-edge",
                identity.getCertificate("demo-edge"));

        var managers = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());

        managers.init(trust);

        trusted = SSLContext.getInstance("TLS");

        trusted.init(null, managers.getTrustManagers(), null);
    }

    private DemoEdgeServer start() throws Exception {
        return DemoEdgeServer.startHttps(ORIGIN, 0, keys);
    }

    private HttpClient client(SSLContext context) {
        return HttpClient.newBuilder()
                .sslContext(context)
                .version(HttpClient.Version.HTTP_1_1)
                .proxy(ProxySelector.of(null))
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    private HttpResponse<String> request(
            HttpClient client, DemoEdgeServer server,
            String scheme, String method, String path)
            throws Exception {

        return client.send(
                HttpRequest.newBuilder(URI.create(
                        scheme + "://127.0.0.1:"
                        + server.port() + path))
                        .timeout(Duration.ofSeconds(5))
                        .method(method,
                                HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private void handshake(String protocol) throws Exception {

        try (var server = start();
             var socket = (SSLSocket) trusted.getSocketFactory()
                     .createSocket("127.0.0.1", server.port())) {

            socket.setSoTimeout(5000);
            socket.setEnabledProtocols(new String[]{protocol});

            SSLParameters parameters = socket.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parameters);

            socket.startHandshake();

            assertEquals(protocol, socket.getSession().getProtocol());
        }
    }

    @Test
    void negotiatesTls13() throws Exception {
        handshake("TLSv1.3");
    }

    @Test
    void negotiatesTls12() throws Exception {
        handshake("TLSv1.2");
    }

    @Test
    void rejectsLegacyTls() throws Exception {
        assertThrows(SSLException.class,
                () -> handshake("TLSv1.1"));
    }

    @Test
    void servesTrustedHttps() throws Exception {

        try (var server = start();
             var client = client(trusted)) {

            assertTrue(server.address().getAddress()
                    .isLoopbackAddress());

            var response = request(
                    client, server, "https", "GET", PATH);

            assertEquals(401, response.statusCode());

            assertEquals("no-store", response.headers()
                    .firstValue("Cache-Control").orElse(""));

            assertTrue(response.headers()
                    .firstValue("Set-Cookie").isEmpty());

            assertEquals("TLSv1.3", response.sslSession()
                    .orElseThrow().getProtocol());
        }
    }

    @Test
    void rejectsUntrustedCertificate() throws Exception {

        try (var server = start();
             var client = client(SSLContext.getDefault())) {

            assertThrows(SSLHandshakeException.class,
                    () -> request(client, server,
                            "https", "GET", PATH));
        }
    }

    @Test
    void rejectsPlaintextHttp() throws Exception {

        try (var server = start();
             var client = client(trusted)) {

            assertThrows(IOException.class,
                    () -> request(client, server,
                            "http", "GET", PATH));
        }
    }

    @Test
    void preservesPrivateRouteIsolationOverTls() throws Exception {

        try (var server = start();
             var client = client(trusted)) {

            for (String path : new String[]{
                    "/api/v1/auth/login",
                    "/api/v1/vehicles",
                    "/actuator/health",
                    "/internal/demo/ready"}) {

                var response = request(
                        client, server, "https", "GET", path);

                assertEquals(404, response.statusCode());
            }

            var denied = request(
                    client, server, "https", "POST", PATH);

            assertEquals(403, denied.statusCode());
        }
    }

    @Test
    void refusesMissingTlsIdentity() {

        assertThrows(NullPointerException.class,
                () -> DemoEdgeServer.startHttps(ORIGIN, 0, null));
    }
}
