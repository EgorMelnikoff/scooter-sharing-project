package edu.rutmiit.enterprise.scooter.service;

import edu.rutmiit.enterprise.scooter.api.ApiException;
import edu.rutmiit.enterprise.scooter.api.ParkingZoneResponse;
import edu.rutmiit.enterprise.scooter.api.CreateParkingZoneRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.sql.SQLException;

@Service
public class IdempotentParkingZoneService {
    private static final String OPERATION = "create-parking-zone-v1";
    private final JdbcTemplate jdbc;
    private final ScooterService scooters;

    public IdempotentParkingZoneService(JdbcTemplate jdbc, ScooterService scooters) {
        this.jdbc = jdbc;
        this.scooters = scooters;
    }

    public record Result(ParkingZoneResponse parkingZone, boolean replayed) {}
    private record Stored(String fingerprint, String state, UUID parkingZoneId, String name, boolean expired) {}

    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 3)
    public Result create(String principal, UUID key, CreateParkingZoneRequest request) {
        if (principal == null || principal.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "В токене отсутствует идентификатор пользователя");
        }
        // Ожидание конкурирующей транзакции ограничено и не превращается в зависший запрос.
        jdbc.execute("SET LOCAL lock_timeout = '1000ms'");
        jdbc.execute("SET LOCAL statement_timeout = '2000ms'");
        String name = request.name().trim();
        String fingerprint = fingerprint(name);
        int claimed;
        try {
            claimed = jdbc.update("""
                INSERT INTO parking_zone_idempotency(principal_id, operation, operation_key, request_fingerprint, state)
                VALUES (?, ?, ?, ?, 'IN_PROGRESS') ON CONFLICT DO NOTHING
                """, principal, OPERATION, key, fingerprint);
        } catch (DataAccessException failure) {
            // Классы-обёртки зависят от translator; PostgreSQL SQLSTATE устойчивее для этого случая.
            if (failure.getMostSpecificCause() instanceof SQLException sql && "55P03".equals(sql.getSQLState())) {
                throw new ApiException(HttpStatus.CONFLICT, "Конкурирующая команда ещё выполняется; повторите тот же ключ позже");
            }
            throw failure;
        }
        if (claimed == 0) {
            // Это отдельная команда: READ COMMITTED видит уже зафиксированную запись победителя.
            Stored stored = jdbc.queryForObject("""
                    SELECT request_fingerprint, state, parking_zone_id, response_name,
                           expires_at <= clock_timestamp() AS expired
                    FROM parking_zone_idempotency WHERE principal_id = ? AND operation = ? AND operation_key = ?
                    """, (row, index) -> new Stored(row.getString("request_fingerprint"), row.getString("state"),
                    row.getObject("parking_zone_id", UUID.class), row.getString("response_name"), row.getBoolean("expired")),
                    principal, OPERATION, key);
            if (stored == null) { throw new IllegalStateException("Запись ключа не найдена после конфликта"); }
            if (stored.expired()) {
                throw new ApiException(HttpStatus.GONE, "Срок ключа истёк; сначала согласуйте результат операции");
            }
            if (!stored.fingerprint().equals(fingerprint)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "Ключ уже использован с другим названием парковочной зоны");
            }
            if (!stored.state().equals("COMPLETED")) {
                throw new ApiException(HttpStatus.CONFLICT, "Команда с этим ключом ещё выполняется");
            }
            return new Result(new ParkingZoneResponse(stored.parkingZoneId(), stored.name()), true);
        }

        // REQUIRED у ScooterService присоединяется к этой же локальной транзакции PostgreSQL.
        ParkingZoneResponse parkingZone = scooters.createParkingZone(new CreateParkingZoneRequest(name));
        int completed = jdbc.update("""
                UPDATE parking_zone_idempotency SET state = 'COMPLETED', parking_zone_id = ?, response_name = ?
                WHERE principal_id = ? AND operation = ? AND operation_key = ?
                """, parkingZone.id(), parkingZone.name(), principal, OPERATION, key);
        if (completed != 1) { throw new IllegalStateException("Не удалось сохранить результат команды"); }
        return new Result(parkingZone, false);
    }

    static String fingerprint(String name) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(name.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("JDK обязан предоставлять SHA-256", impossible);
        }
    }
}
