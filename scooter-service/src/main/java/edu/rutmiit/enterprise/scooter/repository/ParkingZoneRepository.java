package edu.rutmiit.enterprise.scooter.repository;

import edu.rutmiit.enterprise.scooter.domain.ParkingZoneEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ParkingZoneRepository extends JpaRepository<ParkingZoneEntity, UUID> {
}

