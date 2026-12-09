package edu.rutmiit.enterprise.scooter.api;

import edu.rutmiit.enterprise.scooter.service.IdempotentParkingZoneService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.UUID;

@RestController
public class IdempotentParkingZoneController {
    private final IdempotentParkingZoneService parkingZones;

    public IdempotentParkingZoneController(IdempotentParkingZoneService parkingZones) {
        this.parkingZones = parkingZones;
    }

    @PostMapping("/api/parking_zones/idempotent")
    @PreAuthorize("hasRole('FLEET_MANAGER')")
    public ResponseEntity<ParkingZoneResponse> create(Principal principal,
            @RequestHeader("Idempotency-Key") String rawKey, @Valid @RequestBody CreateParkingZoneRequest request) {
        if (!rawKey.matches("(?i)^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Idempotency-Key должен быть полным UUID без кавычек");
        }
        var result = parkingZones.create(principal.getName(), UUID.fromString(rawKey), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Idempotency-Replayed", Boolean.toString(result.replayed())).body(result.parkingZone());
    }
}
