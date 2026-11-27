package com.wjlogistics.backend.fleet.infrastructure.persistence.concurrency;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import com.wjlogistics.backend.fleet.application.VehicleService;
import com.wjlogistics.backend.fleet.application.dto.CreateVehicleRequest;
import com.wjlogistics.backend.fleet.application.dto.VehicleResponse;
import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import com.wjlogistics.backend.fleet.application.exception.VehicleNotFoundException;

import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import com.wjlogistics.backend.fleet.domain.Vehicle;
import com.wjlogistics.backend.fleet.domain.VehicleRepository;
import com.wjlogistics.backend.fleet.application.exception.DuplicateLicensePlateException;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class VehicleConcurrencyTest extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_concurrency_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private VehicleService service;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private CreateVehicleRequest createRequest(String plate) {
        return new CreateVehicleRequest(
                plate,
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                10000L
        );
    }

    @Test
    void shouldUseTransactionalServiceProxy() {
        assertTrue(AopUtils.isAopProxy(service));
    }

    @Test
    void shouldCommitVehicleStatusChange() {

        VehicleResponse created =
                service.create(createRequest("CON1A23"));

        service.startTrip(created.id());

        VehicleResponse retrieved =
                service.findById(created.id());

        assertEquals(
                VehicleStatus.IN_TRANSIT,
                retrieved.status()
        );
    }

    @Test
    void shouldRollbackVehicleCreation() {

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        VehicleResponse created = transaction.execute(status -> {

            VehicleResponse vehicle =
                    service.create(createRequest("CON2B34"));

            status.setRollbackOnly();

            return vehicle;
        });

        assertNotNull(created);

        assertThrows(
                VehicleNotFoundException.class,
                () -> service.findById(created.id())
        );
    }


    @Test
    void shouldPreventConcurrentStatusConflict() throws Exception {

        VehicleResponse created =
                service.create(createRequest("CON3C45"));

        CountDownLatch firstTransactionReady =
                new CountDownLatch(1);

        CountDownLatch releaseFirstTransaction =
                new CountDownLatch(1);

        CountDownLatch secondTransactionStarted =
                new CountDownLatch(1);

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {
            Future<VehicleResponse> first = executor.submit(() -> {

                TransactionTemplate transaction =
                        new TransactionTemplate(transactionManager);

                return transaction.execute(status -> {

                    VehicleResponse response =
                            service.startTrip(created.id());

                    firstTransactionReady.countDown();

                    awaitLatch(releaseFirstTransaction);

                    return response;
                });
            });

            assertTrue(
                    firstTransactionReady.await(10, TimeUnit.SECONDS)
            );

            Future<VehicleResponse> second = executor.submit(() -> {

                secondTransactionStarted.countDown();

                return service.startMaintenance(created.id());
            });

            assertTrue(
                    secondTransactionStarted.await(10, TimeUnit.SECONDS)
            );

            assertThrows(
                    TimeoutException.class,
                    () -> second.get(1, TimeUnit.SECONDS)
            );

            releaseFirstTransaction.countDown();

            assertEquals(
                    VehicleStatus.IN_TRANSIT,
                    first.get(10, TimeUnit.SECONDS).status()
            );

            ExecutionException exception = assertThrows(
                    ExecutionException.class,
                    () -> second.get(10, TimeUnit.SECONDS)
            );

            assertInstanceOf(
                    IllegalStateException.class,
                    exception.getCause()
            );

            VehicleResponse finalState =
                    service.findById(created.id());

            assertEquals(
                    VehicleStatus.IN_TRANSIT,
                    finalState.status()
            );

        } finally {
            releaseFirstTransaction.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private static void awaitLatch(CountDownLatch latch) {

        try {
            if (!latch.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Transaction synchronization timed out"
                );
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }



    @Autowired
    private VehicleRepository vehicleRepository;

    @Test
    void shouldRejectDuplicateLicensePlateThroughService() {

        VehicleResponse original =
                service.create(createRequest("DUP4D56"));

        DuplicateLicensePlateException exception = assertThrows(
                DuplicateLicensePlateException.class,
                () -> service.create(createRequest("dup4d56"))
        );

        assertEquals(
                "License plate already registered: DUP4D56",
                exception.getMessage()
        );

        assertEquals(
                original.id(),
                vehicleRepository.findByLicensePlate("DUP4D56")
                        .orElseThrow()
                        .getId()
        );
    }

    @Test
    void shouldTranslateDatabaseDuplicateLicensePlate() {

        VehicleResponse original =
                service.create(createRequest("DUP5E67"));

        Vehicle duplicate = new Vehicle(
                "DUP5E67",
                "Scania",
                "R 450",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("28000"),
                20000L
        );

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        DuplicateLicensePlateException exception = assertThrows(
                DuplicateLicensePlateException.class,
                () -> transaction.executeWithoutResult(status -> {
                    vehicleRepository.save(duplicate);
                })
        );

        assertEquals(
                "License plate already registered: DUP5E67",
                exception.getMessage()
        );

        assertInstanceOf(
                DataIntegrityViolationException.class,
                exception.getCause()
        );

        long matchingVehicles = vehicleRepository.findAll()
                .stream()
                .filter(vehicle ->
                        vehicle.getLicensePlate().equals("DUP5E67"))
                .count();

        assertEquals(1L, matchingVehicles);

        assertEquals(
                original.id(),
                vehicleRepository.findByLicensePlate("DUP5E67")
                        .orElseThrow()
                        .getId()
        );
    }



    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldPreventConcurrentDuplicateRegistration() throws Exception {

        String plate = "RACE1A23";

        CountDownLatch firstTransactionReady =
                new CountDownLatch(1);

        CountDownLatch releaseFirstTransaction =
                new CountDownLatch(1);

        CompletableFuture<Integer> secondBackendPid =
                new CompletableFuture<>();

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {

            Future<VehicleResponse> first = executor.submit(() -> {

                TransactionTemplate transaction =
                        new TransactionTemplate(transactionManager);

                return transaction.execute(status -> {

                    VehicleResponse created =
                            service.create(createRequest(plate));

                    firstTransactionReady.countDown();

                    awaitLatch(releaseFirstTransaction);

                    return created;
                });
            });

            assertTrue(
                    firstTransactionReady.await(10, TimeUnit.SECONDS)
            );

            Future<VehicleResponse> second = executor.submit(() -> {

                TransactionTemplate transaction =
                        new TransactionTemplate(transactionManager);

                return transaction.execute(status -> {

                    Integer pid = jdbcTemplate.queryForObject(
                            "SELECT pg_backend_pid()",
                            Integer.class
                    );

                    secondBackendPid.complete(pid);

                    return service.create(createRequest(plate));
                });
            });

            int pid = secondBackendPid.get(
                    5,
                    TimeUnit.SECONDS
            );

            long deadline = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(5);

            boolean blocked = false;

            while (System.nanoTime() < deadline) {

                blocked = Boolean.TRUE.equals(
                        jdbcTemplate.queryForObject(
                                "SELECT cardinality(pg_blocking_pids(?)) > 0",
                                Boolean.class,
                                pid
                        )
                );

                if (blocked) {
                    break;
                }

                Thread.sleep(25);
            }

            assertTrue(
                    blocked,
                    "Second transaction must wait for PostgreSQL lock"
            );

            releaseFirstTransaction.countDown();

            VehicleResponse winner =
                    first.get(10, TimeUnit.SECONDS);

            ExecutionException exception = assertThrows(
                    ExecutionException.class,
                    () -> second.get(10, TimeUnit.SECONDS)
            );

            DuplicateLicensePlateException duplicate =
                    assertInstanceOf(
                            DuplicateLicensePlateException.class,
                            exception.getCause()
                    );

            assertInstanceOf(
                    DataIntegrityViolationException.class,
                    duplicate.getCause()
            );

            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM vehicles WHERE license_plate = ?",
                    Long.class,
                    plate
            );

            assertEquals(1L, count.longValue());

            assertEquals(
                    winner.id(),
                    vehicleRepository.findByLicensePlate(plate)
                            .orElseThrow()
                            .getId()
            );

        } finally {

            releaseFirstTransaction.countDown();

            executor.shutdownNow();

            executor.awaitTermination(
                    10,
                    TimeUnit.SECONDS
            );
        }
    }

}
