package com.wjlogistics.gateway.security;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLException;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.util.concurrent.GlobalEventExecutor;
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.netty.DisposableServer;
import reactor.netty.http.HttpProtocol;
import reactor.netty.http.server.HttpServer;

/** Independent loopback-only demo edge transport. */
public final class DemoEdgeServer implements AutoCloseable {

    static final int MAX_CONNECTIONS = 64;
    private static final Duration START_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration STOP_TIMEOUT = Duration.ofSeconds(10);

    private final DisposableServer server;
    private final DefaultChannelGroup channels;

    private DemoEdgeServer(DisposableServer server, DefaultChannelGroup channels) {
        this.server = server;
        this.channels = channels;
    }

    public static DemoEdgeServer start(String origin, int port) {
        return start(port, new DemoBrowserRoutes(origin));
    }

    public static DemoEdgeServer startHttps(
            String origin, int port, KeyManagerFactory keys)
            throws SSLException {
        return startHttps(origin, port, keys, null);
    }

    public static DemoEdgeServer startHttps(
            String origin, int port, KeyManagerFactory keys, Path frontend)
            throws SSLException {

        Objects.requireNonNull(keys, "Missing demo TLS identity");

        var routes = new DemoBrowserRoutes(origin).router();
        if (frontend != null) {
            routes = DemoFrontendRoutes.router(frontend).and(routes);
        }

        SslContext tls = SslContextBuilder.forServer(keys)
                .sslProvider(SslProvider.JDK)
                .protocols("TLSv1.3", "TLSv1.2")
                .build();

        return start(port, routes, tls);
    }

    static DemoEdgeServer start(int port, DemoBrowserRoutes routes) {
        return start(port, routes.router(), null);
    }

    private static DemoEdgeServer start(
            int port, RouterFunction<ServerResponse> routes, SslContext tls) {
        if (port < 0 || port > 65535)
            throw new IllegalArgumentException("Invalid demo edge port");

        var handler = new ReactorHttpHandlerAdapter(
                RouterFunctions.toHttpHandler(routes));

        var channels = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE, true);

        HttpServer transport = HttpServer.create()
                .host("127.0.0.1")
                .port(port)
                .protocol(HttpProtocol.HTTP11)
                .forwarded(false)
                .accessLog(false)
                .wiretap(false)
                .maxConnections(MAX_CONNECTIONS)
                .maxKeepAliveRequests(100)
                .httpRequestDecoder(spec -> spec
                        .maxInitialLineLength(4096)
                        .maxHeaderSize(8192))
                .idleTimeout(Duration.ofSeconds(15))
                .readTimeout(Duration.ofSeconds(5))
                .requestTimeout(Duration.ofSeconds(10))
                .channelGroup(channels);

        if (tls != null) {
            transport = transport.secure(spec -> spec
                    .sslContext(tls)
                    .handshakeTimeout(Duration.ofSeconds(5)));
        }

        DisposableServer server = transport
                .handle((request, response) -> DemoEdgeRequestBodyGuard.handle(request, response, handler))
                .bindNow(START_TIMEOUT);

        return new DemoEdgeServer(server, channels);
    }

    public InetSocketAddress address() {
        return (InetSocketAddress) server.address();
    }

    public int port() {
        return server.port();
    }

    public boolean isRunning() {
        return !server.isDisposed();
    }

    int activeConnections() {
        return channels.size();
    }

    @Override
    public synchronized void close() {
        server.dispose();

        try {
            var closing = channels.close();

            if (!closing.awaitUninterruptibly(STOP_TIMEOUT.toMillis())
                    || !closing.isSuccess()) {
                throw new IllegalStateException(
                        "Demo edge connection shutdown failed");
            }
        } finally {
            server.onDispose().block(STOP_TIMEOUT);
        }
    }
}
