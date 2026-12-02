package com.wjlogistics.backend.identity.infrastructure.persistence;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import com.wjlogistics.backend.identity.application.exception.DuplicateEmailException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.UserStatus;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class UserConcurrencyTest extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_user_concurrency_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private UserRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transaction() {

        TransactionTemplate template =
                new TransactionTemplate(transactionManager);

        template.setTimeout(15);

        return template;
    }

    private User createUser(String email) {

        User user = new User(
                "John Smith",
                email,
                "test-password-hash",
                UserRole.MANAGER
        );

        user.activate();

        return user;
    }

    private void await(CountDownLatch latch) {

        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Timed out waiting for concurrent operation");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private void cleanup(String email) {

        jdbcTemplate.update(
                "DELETE FROM users WHERE email = ?",
                email
        );
    }

    @Test
    void shouldPersistUserAfterTransactionCommit() {

        String email = "commit@example.com";

        try {
            UUID id = transaction().execute(status ->
                    repository.save(createUser(email)).getId()
            );

            assertNotNull(id);
            assertTrue(repository.findById(id).isPresent());

        } finally {
            cleanup(email);
        }
    }

    @Test
    void shouldRollbackUserChanges() {

        String email = "rollback@example.com";

        try {
            User original = repository.save(createUser(email));

            transaction().executeWithoutResult(status -> {

                User user = repository.findByIdForUpdate(
                        original.getId()
                ).orElseThrow();

                user.suspend();
                user.changeRole(UserRole.ADMIN);

                repository.save(user);

                status.setRollbackOnly();
            });

            User restored = repository.findById(
                    original.getId()
            ).orElseThrow();

            assertEquals(UserStatus.ACTIVE, restored.getStatus());
            assertEquals(UserRole.MANAGER, restored.getRole());

        } finally {
            cleanup(email);
        }
    }

    @Test
    void shouldSerializeConcurrentAccountChanges() throws Exception {

        String email = "concurrency@example.com";

        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);

        var executor = Executors.newFixedThreadPool(2);

        try {
            User original = repository.save(createUser(email));

            UUID id = original.getId();

            var first = executor.submit(() ->
                    transaction().executeWithoutResult(status -> {

                        User user = repository.findByIdForUpdate(id)
                                .orElseThrow();

                        user.suspend();
                        repository.save(user);

                        lockAcquired.countDown();

                        await(releaseLock);
                    })
            );

            await(lockAcquired);

            var second = executor.submit(() ->
                    transaction().execute(status -> {

                        secondStarted.countDown();

                        User user = repository.findByIdForUpdate(id)
                                .orElseThrow();

                        assertEquals(
                                UserStatus.SUSPENDED,
                                user.getStatus()
                        );

                        assertThrows(
                                IllegalStateException.class,
                                user::deactivate
                        );

                        return user.getStatus();
                    })
            );

            await(secondStarted);

            assertThrows(
                    TimeoutException.class,
                    () -> second.get(1, TimeUnit.SECONDS)
            );

            releaseLock.countDown();

            first.get(10, TimeUnit.SECONDS);

            assertEquals(
                    UserStatus.SUSPENDED,
                    second.get(10, TimeUnit.SECONDS)
            );

            User restored = repository.findById(id)
                    .orElseThrow();

            assertEquals(
                    UserStatus.SUSPENDED,
                    restored.getStatus()
            );

            assertFalse(restored.canAuthenticate());

        } finally {
            releaseLock.countDown();
            executor.shutdownNow();

            if (!executor.awaitTermination(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Executor did not terminate");
            }

            cleanup(email);
        }
    }

    @Test
    void shouldRejectConcurrentDuplicateEmail() throws Exception {

        String email = "duplicate-concurrent@example.com";

        CountDownLatch firstInserted = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        CountDownLatch releaseCommit = new CountDownLatch(1);

        var executor = Executors.newFixedThreadPool(2);

        try {
            var first = executor.submit(() ->
                    transaction().execute(status -> {

                        User user = repository.save(
                                createUser(email)
                        );

                        firstInserted.countDown();

                        await(releaseCommit);

                        return user.getId();
                    })
            );

            await(firstInserted);

            var second = executor.submit(() -> {

                assertThrows(
                        DuplicateEmailException.class,
                        () -> transaction().execute(status -> {

                            secondStarted.countDown();

                            return repository.save(
                                    createUser(email)
                            );
                        })
                );

                return true;
            });

            await(secondStarted);

            assertThrows(
                    TimeoutException.class,
                    () -> second.get(1, TimeUnit.SECONDS)
            );

            releaseCommit.countDown();

            UUID id = first.get(10, TimeUnit.SECONDS);

            assertTrue(second.get(10, TimeUnit.SECONDS));

            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE email = ?",
                    Long.class,
                    email
            );

            assertEquals(1L, count.longValue());

            assertEquals(
                    id,
                    repository.findByEmail(email)
                            .orElseThrow()
                            .getId()
            );

        } finally {
            releaseCommit.countDown();
            executor.shutdownNow();

            if (!executor.awaitTermination(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Executor did not terminate");
            }

            cleanup(email);
        }
    }
}
