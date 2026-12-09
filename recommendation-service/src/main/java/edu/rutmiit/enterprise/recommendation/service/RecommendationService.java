package edu.rutmiit.enterprise.recommendation.service;

import edu.rutmiit.enterprise.recommendation.api.RecommendationController.*;
import io.micrometer.core.instrument.*;
import org.slf4j.*;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RecommendationService {
    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);
    private final DiagnosticMode diagnostics;
    private final MeterRegistry registry;
    private final AtomicInteger active = new AtomicInteger();
    private final Map<String, Counter> requests;
    private final Map<String, Timer> durations;

    public RecommendationService(DiagnosticMode diagnostics, MeterRegistry registry) {
        this.diagnostics = diagnostics;
        this.registry = registry;
        requests = Map.of("success", registry.counter("recommendation.requests", "result", "success"), "failure", registry.counter("recommendation.requests", "result", "failure"));
        durations = Map.of("success", timer("success"), "failure", timer("failure"));
        Gauge.builder("recommendation.active", active, AtomicInteger::get).description("Currently executing scooter recommendation calculations").register(registry);
    }

    private Timer timer(String result) {
        return Timer.builder("recommendation.processing").description("Scooter recommendation calculation time").tag("result", result).serviceLevelObjectives(Duration.ofMillis(500), Duration.ofSeconds(1)).publishPercentileHistogram().register(registry);
    }

    public RecommendationResponse recommend(RecommendationRequest request) {
        active.incrementAndGet();
        Timer.Sample sample = Timer.start(registry);
        String result = "failure";
        try {
            diagnostics.beforeCall();
            List<RecommendationItem> ranked = request.candidates().stream().map(c -> {
                double distanceScore = 1.0 - Math.min(c.distanceMeters(), 3000) / 3000.0;
                double score = Math.round((0.65 * (c.batteryLevel() / 100.0) + 0.35 * distanceScore) * 1000.0) / 1000.0;
                String reason = c.batteryLevel() >= 75 && c.distanceMeters() <= 500 ? "Высокий заряд и близкое расположение" : c.batteryLevel() < 40 ? "Самокат близко, но заряд ниже среднего" : "Подходит по расстоянию и уровню заряда";
                return new RecommendationItem(c.scooterId(), c.modelName(), score, reason, c.distanceMeters(), c.batteryLevel());
            }).sorted(Comparator.comparingDouble(RecommendationItem::score).reversed()).limit(5).toList();
            result = "success";
            log.atInfo().addKeyValue("event", "recommendation.completed").addKeyValue("candidateCount", request.candidates().size()).log("Scooter recommendations completed");
            return new RecommendationResponse(request.scooterId(), ranked);
        } catch (RuntimeException failure) {
            log.atWarn().addKeyValue("event", "recommendation.failed").addKeyValue("failureType", failure.getClass().getSimpleName()).log("Recommendation failed");
            throw failure;
        } finally {
            sample.stop(durations.get(result));
            requests.get(result).increment();
            active.decrementAndGet();
        }
    }
}
