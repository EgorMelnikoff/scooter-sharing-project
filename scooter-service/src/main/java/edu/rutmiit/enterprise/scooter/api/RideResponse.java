package edu.rutmiit.enterprise.scooter.api;
import edu.rutmiit.enterprise.scooter.domain.RideStatus;
import java.time.Instant; import java.util.UUID;
public record RideResponse(UUID id,UUID scooterId,String customerId,Instant startedAt,Instant completedAt,RideStatus status) {}
