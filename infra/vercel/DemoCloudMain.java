package com.wjlogistics.gateway.security;

import com.wjlogistics.backend.identity.demo.application.DemoSessionService;
import com.wjlogistics.backend.identity.demo.infrastructure.JdbcDemoSessionStore;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Callable;
import org.springframework.http.*;
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.reactive.function.server.RouterFunctions;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.netty.http.HttpProtocol;
import reactor.netty.http.server.HttpServer;

/** Cloud-only demo launcher. Never bootstraps the authenticated application. */
public final class DemoCloudMain {
    private static final String ROLE = "wj_demo_app";

    private static String required(String key) {
        var value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing " + key);
        }
        return value;
    }

    private static String origin() {
        // Vercel's own runtime-defined URLs, never the request's Host/forwarded headers.
        String host = "production".equals(System.getenv("VERCEL_ENV"))
                ? required("VERCEL_PROJECT_PRODUCTION_URL") : required("VERCEL_URL");
        if (!host.matches("[a-z0-9][a-z0-9-]*(?:\\.[a-z0-9][a-z0-9-]*)*\\.vercel\\.app"))
            throw new IllegalStateException("Unexpected Vercel deployment domain");
        return "https://" + host;
    }

    private static HikariDataSource openDatabase() {
        var host = required("WJ_DEMO_DB_HOST");
        var ref = required("WJ_DEMO_DB_PROJECT_REF");
        var secret = required("WJ_DEMO_DB_PASSWORD");
        if (!host.matches("[a-z0-9-]+\\.pooler\\.supabase\\.com")
                || !ref.matches("[a-z]{20}") || !secret.matches("[a-f0-9]{64}"))
            throw new IllegalStateException("Invalid cloud database configuration");
        var config = new HikariConfig();
        // Supavisor session pooler (IPv4); verify both certificate and hostname.
        config.setJdbcUrl("jdbc:postgresql://" + host + ":5432/postgres"
                + "?sslmode=verify-full&sslrootcert=/app/supabase-ca.crt"
                + "&connectTimeout=5&socketTimeout=12&ApplicationName=wj-logistics-demo");
        config.setUsername(ROLE + "." + ref);
        config.setPassword(secret);
        config.setSchema("wj_demo");
        config.setPoolName("WjCloudDemoPool");
        config.setMaximumPoolSize(2);
        config.setMinimumIdle(0);
        config.setConnectionTimeout(5000);
        config.setValidationTimeout(2000);
        config.setInitializationFailTimeout(5000);
        config.setIdleTimeout(30000);
        config.setMaxLifetime(300000);
        var source = new HikariDataSource(config);
        try {
            verifyDatabase(source);
            return source;
        } catch (RuntimeException error) {
            source.close();
            throw error;
        }
    }

    private static void verifyDatabase(HikariDataSource source) {
        var jdbc = new JdbcTemplate(source);
        Boolean valid = jdbc.queryForObject("""
                SELECT current_database() = 'postgres'
                  AND current_user = 'wj_demo_app'
                  AND session_user = 'wj_demo_app'
                  AND current_schema() = 'wj_demo'
                  AND EXISTS (SELECT 1 FROM pg_roles WHERE rolname = current_user
                    AND rolcanlogin AND NOT rolsuper AND NOT rolcreatedb AND NOT rolcreaterole
                    AND NOT rolinherit AND NOT rolreplication AND NOT rolbypassrls AND rolconnlimit = 10)
                  AND NOT pg_has_role(current_user, 'postgres', 'MEMBER')
                  AND has_schema_privilege(current_user, 'wj_demo', 'USAGE')
                  AND NOT has_schema_privilege(current_user, 'wj_demo', 'CREATE')
                  AND has_table_privilege(current_user, 'wj_demo.demo_sessions', 'SELECT')
                  AND has_column_privilege(current_user, 'wj_demo.demo_sessions', 'workspace_id', 'INSERT')
                  AND has_column_privilege(current_user, 'wj_demo.demo_sessions', 'credential_digest', 'INSERT')
                  AND has_column_privilege(current_user, 'wj_demo.demo_sessions', 'created_at', 'INSERT')
                  AND has_column_privilege(current_user, 'wj_demo.demo_sessions', 'expires_at', 'INSERT')
                  AND has_column_privilege(current_user, 'wj_demo.demo_sessions', 'revoked_at', 'UPDATE')
                  AND NOT has_column_privilege(current_user, 'wj_demo.demo_sessions', 'revoked_at', 'INSERT')
                  AND NOT has_column_privilege(current_user, 'wj_demo.demo_sessions', 'workspace_id', 'UPDATE')
                  AND NOT has_column_privilege(current_user, 'wj_demo.demo_sessions', 'credential_digest', 'UPDATE')
                  AND NOT has_column_privilege(current_user, 'wj_demo.demo_sessions', 'created_at', 'UPDATE')
                  AND NOT has_column_privilege(current_user, 'wj_demo.demo_sessions', 'expires_at', 'UPDATE')
                  AND NOT has_table_privilege(current_user, 'wj_demo.demo_sessions', 'DELETE,TRUNCATE,TRIGGER')
                  AND has_table_privilege(current_user, 'wj_demo.demo_admission_gate', 'SELECT')
                  AND has_column_privilege(current_user, 'wj_demo.demo_admission_gate', 'id', 'UPDATE')
                  AND NOT has_table_privilege(current_user, 'wj_demo.demo_admission_gate', 'INSERT,DELETE,TRUNCATE,TRIGGER')
                  AND EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'trg_demo_session_irreversible_revocation'
                    AND tgrelid = 'wj_demo.demo_sessions'::regclass
                    AND tgfoid = 'wj_demo.enforce_demo_session_revocation()'::regprocedure
                    AND tgenabled = 'O' AND NOT tgisinternal)
                  AND (SELECT relrowsecurity FROM pg_class WHERE oid = 'wj_demo.demo_sessions'::regclass)
                  AND (SELECT relrowsecurity FROM pg_class WHERE oid = 'wj_demo.demo_admission_gate'::regclass)
                """, Boolean.class);
        if (!Boolean.TRUE.equals(valid)) throw new IllegalStateException("Unexpected cloud database grants");
        Integer gate = jdbc.queryForObject("SELECT id FROM demo_admission_gate WHERE id=1", Integer.class);
        if (!Integer.valueOf(1).equals(gate)) throw new IllegalStateException("Missing admission gate");
    }

    private static ResponseEntity.BodyBuilder response(HttpStatus status) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore()).header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff");
    }

    private static ResponseEntity<?> unavailable() {
        return response(HttpStatus.SERVICE_UNAVAILABLE).header(HttpHeaders.RETRY_AFTER, "30")
                .body(Map.of("error", "demo_temporarily_unavailable"));
    }

    private static ResponseEntity<?> unauthorized() {
        return response(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid_demo_session"));
    }

    private static Mono<ResponseEntity<?>> blocking(Callable<ResponseEntity<?>> task) {
        return Mono.fromCallable(task).subscribeOn(Schedulers.boundedElastic())
                .timeout(Duration.ofSeconds(12)).onErrorResume(error -> Mono.just(unavailable()));
    }

    public static void main(String[] args) {
        try (var source = openDatabase()) {
            var sessions = new DemoSessionService(new JdbcDemoSessionStore(source), Clock.systemUTC(),
                    DemoSessionService.DEFAULT_CAPACITY);
            var admissionFactory = new DemoAdmissionResponseFactory();
            var origin = origin();
            var lifecycle = new DemoBrowserSessionHandler(origin,
                    credential -> blocking(() -> sessions.authorize(credential)
                            .<ResponseEntity<?>>map(s -> response(HttpStatus.OK).body(
                                    new DemoAdmissionResponseFactory.SessionMetadata(s.workspaceId().toString(),
                                            s.createdAt().toString(), s.expiresAt().toString())))
                            .orElseGet(DemoCloudMain::unauthorized)),
                    credential -> blocking(() -> sessions.revoke(credential)
                            ? response(HttpStatus.NO_CONTENT).build() : unauthorized()));
            var browser = new DemoBrowserRoutes(origin,
                    () -> blocking(() -> sessions.issue().<ResponseEntity<?>>map(i -> admissionFactory.create(
                            i.session().workspaceId().toString(), i.session().createdAt().toString(),
                            i.session().expiresAt().toString(), i.credential(), "Bearer"))
                            .orElseGet(() -> response(HttpStatus.SERVICE_UNAVAILABLE)
                                    .header(HttpHeaders.RETRY_AFTER, "30")
                                    .body(Map.of("error", "demo_capacity_reached")))),
                    lifecycle, new DemoPeerRateLimiter());
            var routes = DemoFrontendRoutes.router(Path.of("/app/frontend")).and(browser.router());
            var handler = new ReactorHttpHandlerAdapter(RouterFunctions.toHttpHandler(routes));
            // The platform terminates public HTTPS. The internal listener is reachable only through its ingress.
            int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
            var server = HttpServer.create().host("0.0.0.0").port(port).protocol(HttpProtocol.HTTP11)
                    .noForwarded().accessLog(false).wiretap(false).maxConnections(64).maxKeepAliveRequests(100)
                    .httpRequestDecoder(spec -> spec.maxInitialLineLength(4096).maxHeaderSize(8192))
                    .idleTimeout(Duration.ofSeconds(15)).readTimeout(Duration.ofSeconds(5))
                    .requestTimeout(Duration.ofSeconds(20))
                    .handle((request, response) -> DemoEdgeRequestBodyGuard.handle(request, response, handler))
                    .bindNow(Duration.ofSeconds(15));
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                server.disposeNow(Duration.ofSeconds(5));
                source.close();
            }, "wj-cloud-demo-shutdown"));
            System.out.println("WJ: CLOUD_DEMO_STARTED_WITH_RESTRICTED_ROLE");
            server.onDispose().block();
        } catch (Exception failure) {
            System.err.println("WJ: CLOUD_DEMO_STARTUP_FAILED: " + failure.getClass().getSimpleName());
            System.exit(1);
        }
    }
}
