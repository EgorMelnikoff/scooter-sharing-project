package edu.rutmiit.enterprise.scooter.api;
import java.util.UUID;
public record RecommendationItem(UUID scooterId,String modelName,double score,String reason,int distanceMeters,int batteryLevel) {}
