package edu.rutmiit.enterprise.scooter.api;
import edu.rutmiit.enterprise.scooter.service.*; import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.web.bind.annotation.*; import java.util.UUID;
@RestController @Profile("!session-auth") @RequestMapping("/api/scooters")
public class RecommendationController {
 private final ScooterService scooters; private final RecommendationClient recommendations;
 public RecommendationController(ScooterService scooters,RecommendationClient recommendations){this.scooters=scooters;this.recommendations=recommendations;}
 @GetMapping("/{id}/recommendations") @PreAuthorize("hasRole('CUSTOMER')")
 public RecommendationResponse recommendations(@PathVariable UUID id){return recommendations.recommend(scooters.recommendationRequest(id));}
}
