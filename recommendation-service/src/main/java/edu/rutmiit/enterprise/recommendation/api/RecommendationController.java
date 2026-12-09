package edu.rutmiit.enterprise.recommendation.api;
import edu.rutmiit.enterprise.recommendation.service.*;
import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.web.bind.annotation.*; import java.util.*;
@RestController @RequestMapping("/internal")
public class RecommendationController {
 private final RecommendationService recommendations; private final DiagnosticMode diagnostics;
 public RecommendationController(RecommendationService recommendations,DiagnosticMode diagnostics){this.recommendations=recommendations;this.diagnostics=diagnostics;}
 @PostMapping("/recommendations") @PreAuthorize("hasRole('SERVICE')")
 public RecommendationResponse recommendations(@RequestBody RecommendationRequest request){return recommendations.recommend(request);}
 @GetMapping("/admin/info") @PreAuthorize("hasRole('OPERATOR')") public Map<String,String> info(){return Map.of("service","recommendation-service","status","ok");}
 @PutMapping("/admin/failure-mode") @PreAuthorize("hasRole('OPERATOR')")
 public DiagnosticMode.Setting changeMode(@RequestParam DiagnosticMode.Mode mode,@RequestParam(defaultValue="90") int seconds){return diagnostics.change(mode,seconds);}
 @GetMapping("/admin/failure-mode") @PreAuthorize("hasRole('OPERATOR')") public DiagnosticMode.Setting currentMode(){return diagnostics.current();}
 public record Candidate(UUID scooterId,String modelName,int batteryLevel,int distanceMeters){}
 public record RecommendationRequest(UUID scooterId,List<Candidate> candidates){public RecommendationRequest{candidates=List.copyOf(candidates);}}
 public record RecommendationItem(UUID scooterId,String modelName,double score,String reason,int distanceMeters,int batteryLevel){}
 public record RecommendationResponse(UUID scooterId,List<RecommendationItem> recommendations){public RecommendationResponse{recommendations=List.copyOf(recommendations);}}
}
