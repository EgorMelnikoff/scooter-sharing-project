package edu.rutmiit.enterprise.scooter.api;
import jakarta.validation.constraints.NotNull; import java.util.UUID;
public record StartRideRequest(@NotNull UUID scooterId) {}
