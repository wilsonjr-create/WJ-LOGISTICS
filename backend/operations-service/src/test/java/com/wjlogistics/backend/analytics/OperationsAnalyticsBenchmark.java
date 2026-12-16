package com.wjlogistics.backend.analytics;

import com.jayway.jsonpath.JsonPath;
import com.wjlogistics.backend.shared.security.jwt.OperationsJwtTestSupport;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "server.address=127.0.0.1",
        "server.ssl.enabled=false"
    }
)
@Testcontainers
class OperationsAnalyticsBenchmark extends OperationsJwtTestSupport {

    private static final String DATABASE =
        "wj_benchmark_" + UUID.randomUUID().toString().replace("-", "");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
        new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName(DATABASE);
        postgres.withUsername("benchmark_user");
        postgres.withPassword("benchmark_fixture_password");
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${local.server.port}")
    private int port;

    private void seed() {

        assertEquals(DATABASE, jdbc.queryForObject(
            "SELECT current_database()", String.class));

        assertEquals(0L, jdbc.queryForObject(
            "SELECT COUNT(*) FROM vehicles", Long.class).longValue());

        jdbc.update("""
            INSERT INTO vehicles (
                id, license_plate, manufacturer, model,
                manufacturing_year, type, load_capacity_kg,
                mileage, status, created_at, updated_at
            )
            SELECT md5('vehicle-' || n)::uuid,
                   'BENCH-' || n, 'Benchmark', 'Truck',
                   2025, 'TRUCK', 24000, 15000,
                   'AVAILABLE', now(), now()
            FROM generate_series(1, 1000) AS n
            """);

        jdbc.update("""
            INSERT INTO drivers (
                id, employee_code, full_name,
                license_category, license_expires_on,
                status, created_at, updated_at
            )
            SELECT md5('driver-' || n)::uuid,
                   'BENCH-' || n, 'Benchmark Driver ' || n,
                   'CE', (current_date + interval '5 years')::date,
                   'AVAILABLE', now(), now()
            FROM generate_series(1, 1000) AS n
            """);

        jdbc.update("""
            INSERT INTO customers (
                id, customer_code, company_name, city,
                country_code, status, created_at, updated_at
            )
            VALUES (
                md5('benchmark-customer')::uuid,
                'BENCH-CUSTOMER', 'Benchmark Customer',
                'Zaragoza', 'ES', 'ACTIVE',
                now() - interval '25 days', now()
            )
            """);

        jdbc.update("""
            INSERT INTO cargo_orders (
                id, reference, customer_id, description,
                weight_kg, origin_city, origin_country,
                destination_city, destination_country,
                status, created_at, updated_at
            )
            SELECT md5('cargo-' || n)::uuid,
                   'BENCH-C-' || n,
                   md5('benchmark-customer')::uuid,
                   'Synthetic benchmark cargo',
                   1500, 'Zaragoza', 'ES', 'Madrid', 'ES',
                   CASE WHEN n <= 10000
                        THEN 'DELIVERED' ELSE 'READY' END,
                   now() - interval '25 days', now()
            FROM generate_series(1, 10100) AS n
            """);

        jdbc.update("""
            INSERT INTO dispatches (
                id, reference, cargo_id, vehicle_id,
                driver_id, status, created_at,
                started_at, ended_at
            )
            SELECT md5('dispatch-' || n)::uuid,
                   'BENCH-D-' || n,
                   md5('cargo-' || n)::uuid,
                   md5('vehicle-' || ((n - 1) % 1000 + 1))::uuid,
                   md5('driver-' || ((n - 1) % 1000 + 1))::uuid,
                   CASE WHEN n <= 10000
                        THEN 'COMPLETED' ELSE 'PLANNED' END,
                   CASE WHEN n <= 10000 THEN
                       now() - interval '1 day'
                       - (n % 20) * interval '1 day'
                       - interval '3 hours' ELSE now() END,
                   CASE WHEN n <= 10000 THEN
                       now() - interval '1 day'
                       - (n % 20) * interval '1 day'
                       - interval '2 hours' ELSE NULL END,
                   CASE WHEN n <= 10000 THEN
                       now() - interval '1 day'
                       - (n % 20) * interval '1 day'
                       ELSE NULL END
            FROM generate_series(1, 10100) AS n
            """);

        jdbc.execute("ANALYZE");

        System.out.println("BENCHMARK FIXTURES CREATED");
    }

    private static double measure(
        HttpClient client, HttpRequest request
    ) throws Exception {

        long started = System.nanoTime();

        var response = client.send(
            request, HttpResponse.BodyHandlers.ofString());

        double elapsed = (System.nanoTime() - started) / 1_000_000.0;

        assertEquals(200, response.statusCode());

        assertEquals("no-store", response.headers()
            .firstValue("Cache-Control").orElseThrow());

        var json = JsonPath.parse(response.body());

        Map<String, Long> expected = Map.ofEntries(
            Map.entry("$.fleet.total", 1000L),
            Map.entry("$.fleet.available", 900L),
            Map.entry("$.fleet.allocated", 100L),
            Map.entry("$.fleet.utilizationPercent", 10L),
            Map.entry("$.drivers.total", 1000L),
            Map.entry("$.drivers.available", 900L),
            Map.entry("$.drivers.reserved", 100L),
            Map.entry("$.dispatches.planned", 100L),
            Map.entry("$.dispatches.completed", 10000L),
            Map.entry("$.dispatches.inTransit", 0L),
            Map.entry("$.dispatches.cancelled", 0L),
            Map.entry("$.deliveries.completed", 10000L),
            Map.entry("$.deliveries.weightKg", 15000000L),
            Map.entry("$.deliveries.averageDurationSeconds", 7200L)
        );

        expected.forEach((key, value) -> {
            Number actual = json.read(key);
            assertNotNull(actual, key);
            assertEquals(value.doubleValue(),
                actual.doubleValue(), 0.000001, key);
        });

        List<?> daily = json.read("$.daily");
        assertEquals(30, daily.size());

        return elapsed;
    }

    private static double percentile(
        List<Double> samples, double p
    ) {
        return samples.get(
            Math.max(0, (int) Math.ceil(samples.size() * p) - 1));
    }

    @Test
    void measuresAuthenticatedAnalyticsUnderConcurrentLoad()
        throws Exception {

        seed();

        try (var client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .build()) {

            var request = HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + port
                    + "/api/v1/analytics/operations"))
                .header("Authorization", "Bearer " + token("MANAGER"))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

            for (int i = 0; i < 10; i++) {
                measure(client, request);
            }

            for (int[] stage : new int[][]{
                {1, 512},
                {4, 512},
                {8, 512},
                {16, 512},
                {8, 8192}
            }) {

                int concurrency = stage[0];
                int requests = stage[1];

                List<Callable<Double>> tasks = new ArrayList<>();
                List<Double> samples = new ArrayList<>();

                for (int i = 0; i < requests; i++) {
                    tasks.add(() -> measure(client, request));
                }

                long started = System.nanoTime();

                try (var workers =
                    Executors.newFixedThreadPool(concurrency)) {

                    for (var result :
                        workers.invokeAll(tasks, 240, TimeUnit.SECONDS)) {

                        assertFalse(result.isCancelled());
                        samples.add(result.get());
                    }
                }

                double seconds =
                    (System.nanoTime() - started) / 1_000_000_000.0;

                assertEquals(requests, samples.size());
                samples.sort(Comparator.naturalOrder());

                System.out.printf(Locale.ROOT,
                    "BENCHMARK concurrency=%d requests=%d "
                    + "p50_ms=%.2f p95_ms=%.2f p99_ms=%.2f "
                    + "max_ms=%.2f requests_per_second=%.2f%n",
                    concurrency, samples.size(),
                    percentile(samples, 0.50),
                    percentile(samples, 0.95),
                    percentile(samples, 0.99),
                    samples.getLast(),
                    samples.size() / seconds);
            }

            System.out.println("BENCHMARK ALL RESPONSES VERIFIED");
        }
    }
}
