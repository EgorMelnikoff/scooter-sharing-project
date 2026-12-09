package edu.rutmiit.enterprise.scooter.api;

import edu.rutmiit.enterprise.scooter.service.ScooterService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ScooterController {
    private final ScooterService service;

    public ScooterController(ScooterService service) {
        this.service = service;
    }

    @GetMapping("/parking_zones")
    @PreAuthorize("hasAnyRole('CUSTOMER','FLEET_MANAGER')")
    List<ParkingZoneResponse> parkingZones() {
        return service.parkingZones();
    }

    @PostMapping("/parking_zones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('FLEET_MANAGER')")
    ParkingZoneResponse createParkingZone(@Valid @RequestBody CreateParkingZoneRequest request) {
        return service.createParkingZone(request);
    }

    @GetMapping("/scooters")
    @PreAuthorize("hasAnyRole('CUSTOMER','FLEET_MANAGER','MECHANIC')")
    List<ScooterResponse> scooters() {
        return service.scooters();
    }

    @GetMapping("/scooters/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','FLEET_MANAGER','MECHANIC')")
    ScooterResponse scooter(@PathVariable UUID id) {
        return service.scooter(id);
    }

    @PostMapping("/scooters")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('FLEET_MANAGER')")
    ScooterResponse createScooter(@Valid @RequestBody CreateScooterRequest request) {
        return service.createScooter(request);
    }

    @PostMapping("/scooters/{id}/maintenance")
    @PreAuthorize("hasRole('MECHANIC')")
    ScooterResponse markForMaintenance(@PathVariable UUID id) {
        return service.markForMaintenance(id);
    }

    @DeleteMapping("/scooters/{id}/maintenance")
    @PreAuthorize("hasRole('MECHANIC')")
    ScooterResponse releaseFromMaintenance(@PathVariable UUID id) {
        return service.releaseFromMaintenance(id);
    }

    @PostMapping("/rides")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    RideResponse startRide(Principal principal, @Valid @RequestBody StartRideRequest request) {
        return service.startRide(principal.getName(), request.scooterId());
    }

    @PostMapping("/rides/{id}/complete")
    @PreAuthorize("hasRole('CUSTOMER')")
    RideResponse completeRide(Principal principal, @PathVariable UUID id) {
        return service.completeRide(principal.getName(), id);
    }

    @GetMapping("/rides/mine")
    @PreAuthorize("hasRole('CUSTOMER')")
    List<RideResponse> myRides(Principal principal) {
        return service.myRides(principal.getName());
    }
}
