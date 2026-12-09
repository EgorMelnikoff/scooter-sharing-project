package edu.rutmiit.enterprise.scooter.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateParkingZoneRequest(
        @NotBlank @Size(max = 200) String name
) {
}

