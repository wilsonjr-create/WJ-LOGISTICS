package com.wjlogistics.gateway.security;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Map;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoSessionHttpClientTest {

    private static final String PATH = "/api/demo/v1/session";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String ID = "12345678-1234-1234-1234-123456789abc";

    private HttpServer server;
    private DemoSessionHttpClient client;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicBoolean authorized = new AtomicBoolean();

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.start();
        client = new DemoSessionHttpClient(URI.create(
                "http://127.0.0.1:" + server.getAddress().getPort() + PATH));
    }

    @AfterEach void stop() { server.stop(0); }

    private String json() {
        Instant now = Instant.now().minusSeconds(1);
        return """
                {"workspaceId":"%s","createdAt":"%s","expiresAt":"%s"}
                """.formatted(ID,now,now.plusSeconds(1800));
    }

    private void serve(int status,String type,String body) {
        server.createContext(PATH,e -> {
            try {
                calls.incrementAndGet();
                method.set(e.getRequestMethod());
                authorized.set(("Bearer " + TOKEN).equals(
                        e.getRequestHeaders().getFirst("Authorization"))
                        && !e.getRequestHeaders().containsKey("Cookie"));

                if (type != null) e.getResponseHeaders().set("Content-Type",type);
                e.getResponseHeaders().set("X-Upstream-Secret",TOKEN);
                e.getResponseHeaders().set("Set-Cookie","untrusted=" + TOKEN);
                e.getResponseHeaders().set("Location","/trap");

                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                e.sendResponseHeaders(status,status == 204 ? -1 : bytes.length);
                if (status != 204) e.getResponseBody().write(bytes);
            } finally { e.close(); }
        });
    }

    private ResponseEntity<?> get() {
        return client.current(TOKEN).block(Duration.ofSeconds(10));
    }

    private ResponseEntity<?> delete() {
        return client.revoke(TOKEN).block(Duration.ofSeconds(10));
    }

    private void safe(ResponseEntity<?> r,int status) {
        assertEquals(status,r.getStatusCode().value());
        assertEquals("no-store",r.getHeaders().getCacheControl());
        assertNull(r.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertNull(r.getHeaders().getFirst("X-Upstream-Secret"));
        assertNull(r.getHeaders().getFirst(HttpHeaders.LOCATION));
    }

    @Test void queriesActiveSession() {
        serve(200,"application/json",json());
        var r = get();
        safe(r,200);
        assertTrue(r.getBody().toString().contains(ID));
        assertFalse(r.getBody().toString().contains(TOKEN));
        assertTrue(authorized.get());
        assertEquals("GET",method.get());
        assertEquals(1,calls.get());
    }

    @Test void revokesSession() {
        serve(204,null,"");
        var r = delete();
        safe(r,204);
        assertNull(r.getBody());
        assertTrue(authorized.get());
        assertEquals("DELETE",method.get());
        assertEquals(1,calls.get());
    }

    @Test void rejectsInvalidCredentialLocally() {
        safe(client.current("private.jwt.token").block(),401);
        safe(client.revoke(null).block(),401);
        assertEquals(0,calls.get());
    }

    @Test void sanitizesUnauthorizedResponses() {
        serve(401,"application/json",TOKEN);
        safe(get(),401);
        safe(delete(),401);
        assertEquals(2,calls.get());
    }

    @Test void sanitizesUnavailableResponse() {
        serve(503,"application/json",TOKEN);
        var r = get();
        safe(r,503);
        assertEquals("30",r.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        assertEquals(Map.of("error","demo_temporarily_unavailable"),r.getBody());
    }

    @Test void rejectsUnexpectedStatus() {
        serve(204,null,"");
        safe(get(),502);
    }

    @Test void rejectsWrongContentType() {
        serve(200,"text/html",json());
        safe(get(),502);
    }

    @Test void rejectsOversizedMetadata() {
        serve(200,"application/json","x".repeat(4097));
        safe(get(),502);
    }

    @Test void neverFollowsRedirect() {
        var redirected = new AtomicInteger();
        server.createContext("/trap",e -> {
            redirected.incrementAndGet();
            e.sendResponseHeaders(200,-1);
            e.close();
        });
        serve(307,"application/json",TOKEN);
        safe(delete(),502);
        assertEquals(0,redirected.get());
        assertEquals(1,calls.get());
        assertNotNull(new DemoSessionHttpClient());
    }
}
