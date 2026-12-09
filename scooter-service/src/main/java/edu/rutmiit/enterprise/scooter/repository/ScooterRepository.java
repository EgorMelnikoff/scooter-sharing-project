package edu.rutmiit.enterprise.scooter.repository;

import edu.rutmiit.enterprise.scooter.domain.ScooterEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScooterRepository extends JpaRepository<ScooterEntity, UUID> {
    boolean existsBySerialNumber(String serialNumber);

    @Override
    @EntityGraph(attributePaths = "parkingZone")
    List<ScooterEntity> findAll();

    @Override
    @EntityGraph(attributePaths = "parkingZone")
    Optional<ScooterEntity> findById(UUID id);
}

