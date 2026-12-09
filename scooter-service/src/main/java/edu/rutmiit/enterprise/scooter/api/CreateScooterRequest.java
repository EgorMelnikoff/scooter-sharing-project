package edu.rutmiit.enterprise.scooter.api;
import jakarta.validation.constraints.*;
import java.util.UUID;
public record CreateScooterRequest(
    @NotBlank @Size(max=120) String modelName,
    @NotBlank @Pattern(regexp="[A-Za-z0-9-]{6,32}") String serialNumber,
    @NotNull UUID parkingZoneId,
    @NotNull @Min(0) @Max(100) Integer batteryLevel,
    @DecimalMin("-90.0") @DecimalMax("90.0") double latitude,
    @DecimalMin("-180.0") @DecimalMax("180.0") double longitude
) {}
