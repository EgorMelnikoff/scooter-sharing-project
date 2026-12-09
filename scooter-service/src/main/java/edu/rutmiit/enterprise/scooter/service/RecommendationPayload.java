package edu.rutmiit.enterprise.scooter.service;
import edu.rutmiit.enterprise.scooter.api.RecommendationItem; import java.util.*;
public record RecommendationPayload(UUID scooterId,List<RecommendationItem> recommendations) {
 public RecommendationPayload { if(scooterId==null||recommendations==null)throw new IllegalArgumentException("Неполный ответ рекомендаций"); recommendations=List.copyOf(recommendations); }
}
