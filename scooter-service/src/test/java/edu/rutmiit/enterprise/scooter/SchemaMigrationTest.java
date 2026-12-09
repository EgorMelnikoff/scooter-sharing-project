package edu.rutmiit.enterprise.scooter;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.DriverManager;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class SchemaMigrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17.6-alpine");

    @Test
    void laterMigrationBackfillsRowsCreatedByTheEarlierSchema() throws Exception {
        Flyway upToVersionTwo = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .target("2")
                .load();

        assertThat(upToVersionTwo.migrate().migrationsExecuted).isEqualTo(2);
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            UUID parkingZoneId = UUID.randomUUID();
            try (var parkingZone = connection.prepareStatement(
                    "insert into parking_zones(id, name) values (?, ?)")) {
                parkingZone.setObject(1, parkingZoneId);
                parkingZone.setString(2, "Парковка до миграции V3");
                parkingZone.executeUpdate();
            }
            try (var scooter = connection.prepareStatement(
                    "insert into scooters(id, model_name, serial_number, parking_zone_id, status, battery_level) " +
                            "values (?, ?, ?, ?, ?, ?)")) {
                scooter.setObject(1, UUID.randomUUID());
                scooter.setString(2, "Самокат до миграции V3");
                scooter.setString(3, "SC-00000000001");
                scooter.setObject(4, parkingZoneId);
                scooter.setString(5, "AVAILABLE");
                scooter.setInt(6, 95);
                scooter.executeUpdate();
            }
        }

        Flyway upToVersionThree = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .target("3")
                .load();
        assertThat(upToVersionThree.migrate().migrationsExecuted).isOne();

        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.prepareStatement(
                     "select battery_level, created_at from scooters where serial_number = ?")) {
            statement.setString(1, "SC-00000000001");
            try (var result = statement.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getInt("battery_level")).isEqualTo(95);
                assertThat(result.getObject("created_at")).isNotNull();
            }
        }
        Flyway latest = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(3);
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement();
             var result = statement.executeQuery("select count(*) from parking_zone_idempotency")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getInt(1)).isZero();
        }
    }
}
