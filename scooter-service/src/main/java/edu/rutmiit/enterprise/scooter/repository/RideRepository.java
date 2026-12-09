package edu.rutmiit.enterprise.scooter.repository;
import edu.rutmiit.enterprise.scooter.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RideRepository extends JpaRepository<RideEntity,UUID> {
 Optional<RideEntity> findByIdAndCustomerId(UUID id,String customerId);
 List<RideEntity> findByCustomerIdOrderByStartedAtDesc(String customerId);
 boolean existsByScooterIdAndStatus(UUID scooterId,RideStatus status);
}
