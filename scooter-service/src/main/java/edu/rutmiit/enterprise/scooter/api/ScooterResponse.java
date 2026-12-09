package edu.rutmiit.enterprise.scooter.api;
import edu.rutmiit.enterprise.scooter.domain.ScooterStatus;
import java.util.UUID;
public record ScooterResponse(UUID id, String modelName, String serialNumber, UUID parkingZoneId,
                              String parkingZoneName, Integer batteryLevel, double latitude,
                              double longitude, ScooterStatus status) {}
