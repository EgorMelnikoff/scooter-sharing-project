package edu.rutmiit.enterprise.scooter.service;
import java.util.*;
public record RecommendationRequest(UUID scooterId,List<Candidate> candidates) {
 public RecommendationRequest { candidates=List.copyOf(candidates); }
 public record Candidate(UUID scooterId,String modelName,int batteryLevel,int distanceMeters) {}
}
