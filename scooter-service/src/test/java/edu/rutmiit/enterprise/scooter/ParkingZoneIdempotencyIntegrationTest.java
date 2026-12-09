package edu.rutmiit.enterprise.scooter;

import edu.rutmiit.enterprise.scooter.api.ApiException;
import edu.rutmiit.enterprise.scooter.api.CreateParkingZoneRequest;
import edu.rutmiit.enterprise.scooter.service.IdempotentParkingZoneService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"management.server.port=0", "app.outbox.enabled=false"})
@ActiveProfiles("session-auth")
@Testcontainers(disabledWithoutDocker = true)
class ParkingZoneIdempotencyIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired IdempotentParkingZoneService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void sameKeyReplaysSameSnapshotWithoutCreatingAnotherParkingZone() {
        UUID key = UUID.randomUUID();
        String name = "Replay " + key;
        var first = service.create("fleet_manager", key, new CreateParkingZoneRequest(name));
        var repeat = service.create("fleet_manager", key, new CreateParkingZoneRequest(" " + name + " "));
        assertThat(first.replayed()).isFalse();
        assertThat(repeat.replayed()).isTrue();
        assertThat(repeat.parkingZone()).isEqualTo(first.parkingZone());
        assertThat(countParkingZones(name)).isEqualTo(1);
        jdbc.update("update parking_zones set name = 'Renamed' where id = ?", first.parkingZone().id());
        assertThat(service.create("fleet_manager", key, new CreateParkingZoneRequest(name)).parkingZone()).isEqualTo(first.parkingZone());
    }

    @Test
    void changedPayloadIsRejectedWithoutAnotherEffect() {
        UUID key = UUID.randomUUID();
        service.create("fleet_manager", key, new CreateParkingZoneRequest("First " + key));
        assertThatThrownBy(() -> service.create("fleet_manager", key, new CreateParkingZoneRequest("Second " + key)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT));
        assertThat(countParkingZones("Second " + key)).isZero();
    }

    @Test
    void sameKeyFromDifferentPrincipalsDoesNotLeakAnotherResult() {
        UUID key = UUID.randomUUID();
        var first = service.create("fleet_manager-a", key, new CreateParkingZoneRequest("Scoped " + key));
        var second = service.create("fleet_manager-b", key, new CreateParkingZoneRequest("Scoped " + key));
        assertThat(second.replayed()).isFalse();
        assertThat(second.parkingZone().id()).isNotEqualTo(first.parkingZone().id());
    }

    @Test
    void expiredKeyIsNotSilentlyReused() {
        UUID key = UUID.randomUUID();
        String name = "Expired " + key;
        service.create("fleet_manager", key, new CreateParkingZoneRequest(name));
        jdbc.update("update parking_zone_idempotency set expires_at = clock_timestamp() - interval '1 second' where operation_key = ?", key);
        assertThatThrownBy(() -> service.create("fleet_manager", key, new CreateParkingZoneRequest(name)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.GONE));
        assertThat(countParkingZones(name)).isEqualTo(1);
    }

    @Test
    void outerRollbackRemovesBothEffectAndKey() {
        UUID key = UUID.randomUUID();
        String name = "Rollback " + key;
        assertThatThrownBy(() -> new TransactionTemplate(transactions).execute(status -> {
            service.create("fleet_manager", key, new CreateParkingZoneRequest(name));
            throw new IllegalStateException("Отказ до фиксации");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(countParkingZones(name)).isZero();
        assertThat(countKeys(key)).isZero();
        assertThat(service.create("fleet_manager", key, new CreateParkingZoneRequest(name)).replayed()).isFalse();
    }

    @Test
    void databaseErrorDoesNotLeaveAClaimedKey() {
        UUID key = UUID.randomUUID();
        assertThatThrownBy(() -> service.create("fleet_manager", key, new CreateParkingZoneRequest("x".repeat(201))))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(countKeys(key)).isZero();
        assertThat(service.create("fleet_manager", key, new CreateParkingZoneRequest("Corrected " + key)).replayed()).isFalse();
    }

    @Test
    void differentKeysRepresentTwoIntentionsEvenWithTheSameName() {
        String name = "Two intentions " + UUID.randomUUID();
        var first = service.create("fleet_manager", UUID.randomUUID(), new CreateParkingZoneRequest(name));
        var second = service.create("fleet_manager", UUID.randomUUID(), new CreateParkingZoneRequest(name));
        assertThat(second.parkingZone().id()).isNotEqualTo(first.parkingZone().id());
        assertThat(countParkingZones(name)).isEqualTo(2);
    }

    @Test
    void waitingForConcurrentOwnerIsBoundedAndDoesNotApplyAnotherEffect() throws Exception {
        UUID key = UUID.randomUUID();
        String name = "Lock owner " + key;
        var claimed = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var owner = pool.submit(() -> new TransactionTemplate(transactions).execute(status -> {
                var result = service.create("fleet_manager", key, new CreateParkingZoneRequest(name));
                claimed.countDown();
                try {
                    if (!release.await(8, TimeUnit.SECONDS)) { throw new IllegalStateException("Тест не освободил владельца"); }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                }
                return result;
            }));
            try {
                assertThat(claimed.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> service.create("fleet_manager", key, new CreateParkingZoneRequest(name)))
                        .isInstanceOfSatisfying(ApiException.class,
                                error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT));
            } finally {
                release.countDown();
            }
            assertThat(owner.get(5, TimeUnit.SECONDS).replayed()).isFalse();
            assertThat(countParkingZones(name)).isEqualTo(1);
            assertThat(countKeys(key)).isEqualTo(1);
        }
    }

    @Test
    void concurrentDuplicatesCommitOneEffect() throws Exception {
        UUID key = UUID.randomUUID();
        String name = "Concurrent " + key;
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> { start.await(); return service.create("fleet_manager", key, new CreateParkingZoneRequest(name)); });
            var second = pool.submit(() -> { start.await(); return service.create("fleet_manager", key, new CreateParkingZoneRequest(name)); });
            start.countDown();
            var a = first.get(8, TimeUnit.SECONDS);
            var b = second.get(8, TimeUnit.SECONDS);
            assertThat(a.parkingZone()).isEqualTo(b.parkingZone());
            assertThat(a.replayed()).isNotEqualTo(b.replayed());
            assertThat(countParkingZones(name)).isEqualTo(1);
            assertThat(countKeys(key)).isEqualTo(1);
        }
    }

    int countParkingZones(String name) {
        return jdbc.queryForObject("select count(*) from parking_zones where name = ?", Integer.class, name);
    }

    @Test
    void missingPrincipalIsRejectedBeforeAnyEffect() {
        String name="Missing subject " + UUID.randomUUID();
        for (String principal : new String[]{null, "", " "}) {
            assertThatThrownBy(() -> service.create(principal, UUID.randomUUID(), new CreateParkingZoneRequest(name)))
                    .isInstanceOfSatisfying(ApiException.class, failure ->
                            assertThat(failure.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
        }
        assertThat(countParkingZones(name)).isZero();
    }

    int countKeys(UUID key) {
        return jdbc.queryForObject("select count(*) from parking_zone_idempotency where operation_key = ?", Integer.class, key);
    }
}
