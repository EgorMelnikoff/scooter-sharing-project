package edu.rutmiit.enterprise.scooter.api;
import java.util.*;
public record RecommendationResponse(UUID scooterId,List<RecommendationItem> recommendations,boolean degraded,String reason) {
 public RecommendationResponse { recommendations=List.copyOf(recommendations); }
 public RecommendationResponse(UUID scooterId,List<RecommendationItem> recommendations){this(scooterId,recommendations,false,null);}
}
