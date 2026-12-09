package edu.rutmiit.enterprise.scooter;

import edu.rutmiit.enterprise.scooter.api.*;
import edu.rutmiit.enterprise.scooter.service.*;
import edu.rutmiit.enterprise.events.MessagingTopology;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties={"management.server.port=0","app.outbox.enabled=false"})
@ActiveProfiles("session-auth")
@Testcontainers(disabledWithoutDocker=true)
class OutboxIntegrationTest {
    @Container static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:17.6-alpine");
    @Container static final RabbitMQContainer BROKER = new RabbitMQContainer("rabbitmq:4.3.6-management-alpine");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", DB::getJdbcUrl);
        r.add("spring.datasource.username", DB::getUsername);
        r.add("spring.datasource.password", DB::getPassword);
        r.add("spring.rabbitmq.host", BROKER::getHost);
        r.add("spring.rabbitmq.port", () -> BROKER.getMappedPort(5672));
        r.add("spring.rabbitmq.username", () -> "guest");
        r.add("spring.rabbitmq.password", () -> "guest");
    }
    @Autowired ScooterService scooters;
    @Autowired OutboxRelay relay;
    @Autowired RabbitTemplate rabbit;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager manager;

    private CreateScooterRequest request() {
        var parkingZone = scooters.createParkingZone(new CreateParkingZoneRequest("Outbox parkingZone " + UUID.randomUUID()));
        String serialNumber = "978" + String.format("%010d", System.nanoTime() % 10_000_000_000L);
        return new CreateScooterRequest("City scooter", serialNumber, parkingZone.id(), 95, 55.7512, 37.6184);
    }

    @Test void businessRowAndEventCommitTogether() {
        var scooter = scooters.createScooter(request());
        var ride = scooters.startRide("outbox-customer", scooter.id());
        assertThat(jdbc.queryForObject("select count(*) from outbox_events where payload::jsonb->'data'->>'rideId'=?",
                Integer.class, ride.id().toString())).isOne();
    }

    @Test void outboxInsertFailureRollsBackRideAndScooterState() {
        var input = request();
        jdbc.execute("alter table outbox_events add constraint test_reject_outbox check (event_type <> 'ride.started.v1') not valid");
        try {
            var scooter = scooters.createScooter(input);
            assertThatThrownBy(() -> scooters.startRide("outbox-customer", scooter.id())).isInstanceOf(RuntimeException.class);
            assertThat(jdbc.queryForObject("select count(*) from rides where scooter_id=?", Integer.class, scooter.id())).isZero();
        } finally { jdbc.execute("alter table outbox_events drop constraint test_reject_outbox"); }
    }

    @Test void outerRollbackRemovesBothRows() {
        var input = request();
        var tx = new TransactionTemplate(manager);
        tx.executeWithoutResult(status -> { var scooter = scooters.createScooter(input); scooters.startRide("outbox-customer", scooter.id()); status.setRollbackOnly(); });
        assertThat(jdbc.queryForObject("select count(*) from scooters where serial_number=?", Integer.class, input.serialNumber())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from outbox_events where event_type='ride.started.v1'", Integer.class)).isZero();
    }

    @Test void onlyRideOwnerCanCompleteRideAndScooterReturnsToFleet() {
        var scooter = scooters.createScooter(request());
        var ride = scooters.startRide("ride-owner", scooter.id());
        assertThatThrownBy(() -> scooters.completeRide("another-customer", ride.id()))
                .isInstanceOfSatisfying(edu.rutmiit.enterprise.scooter.api.ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND));
        var completed = scooters.completeRide("ride-owner", ride.id());
        assertThat(completed.status()).isEqualTo(edu.rutmiit.enterprise.scooter.domain.RideStatus.COMPLETED);
        assertThat(scooters.scooter(scooter.id()).status()).isEqualTo(edu.rutmiit.enterprise.scooter.domain.ScooterStatus.AVAILABLE);
    }

    @Test void activeRidePreventsAnotherRentalAndMaintenanceTransition() {
        var scooter = scooters.createScooter(request());
        scooters.startRide("ride-owner", scooter.id());
        assertThatThrownBy(() -> scooters.startRide("another-customer", scooter.id()))
                .isInstanceOfSatisfying(edu.rutmiit.enterprise.scooter.api.ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT));
        assertThatThrownBy(() -> scooters.markForMaintenance(scooter.id()))
                .isInstanceOfSatisfying(edu.rutmiit.enterprise.scooter.api.ApiException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT));
    }

    @Test void mandatoryReturnRemainsPendingThenSameEventIsDelivered() {
        var scooter = scooters.createScooter(request());
        var ride = scooters.startRide("outbox-customer", scooter.id());
        UUID eventId = jdbc.queryForObject("select id from outbox_events where payload::jsonb->'data'->>'rideId'=?",
                UUID.class, ride.id().toString());
        String key = "unbound." + UUID.randomUUID();
        jdbc.update("update outbox_events set routing_key=? where id=?", key, eventId);
        relay.publishOne(eventId);
        assertThat(jdbc.queryForObject("select published_at is null from outbox_events where id=?", Boolean.class, eventId)).isTrue();
        assertThat(jdbc.queryForObject("select attempt_count from outbox_events where id=?", Integer.class, eventId)).isOne();

        var admin = new RabbitAdmin(rabbit.getConnectionFactory());
        String queue = "test." + UUID.randomUUID();
        admin.declareQueue(new Queue(queue, true));
        admin.declareBinding(new Binding(queue, Binding.DestinationType.QUEUE,
                MessagingTopology.DOMAIN_EXCHANGE, key, null));
        relay.publishOne(eventId);
        assertThat(jdbc.queryForObject("select published_at is not null from outbox_events where id=?", Boolean.class, eventId)).isTrue();
        Message delivered = rabbit.receive(queue, 5000);
        assertThat(delivered).isNotNull();
        assertThat(delivered.getMessageProperties().getMessageId()).isEqualTo(eventId.toString());
        assertThat(delivered.getMessageProperties().getReceivedDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
    }
}
