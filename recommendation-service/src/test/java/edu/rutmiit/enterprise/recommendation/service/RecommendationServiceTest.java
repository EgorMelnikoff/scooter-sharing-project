package edu.rutmiit.enterprise.recommendation.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import edu.rutmiit.enterprise.recommendation.api.RecommendationController;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class RecommendationServiceTest {
    @Test
    void ranksNearbyChargedScootersAheadOfDistantLowBatteryCandidates() {
        var registry = new SimpleMeterRegistry();
        try {
            var service = new RecommendationService(new DiagnosticMode(), registry);
            var best = UUID.randomUUID();
            var weak = UUID.randomUUID();
            var request = new edu.rutmiit.enterprise.recommendation.api.RecommendationController.RecommendationRequest(
                    UUID.randomUUID(), java.util.List.of(
                    new edu.rutmiit.enterprise.recommendation.api.RecommendationController.Candidate(weak, "Basic", 25, 2400),
                    new edu.rutmiit.enterprise.recommendation.api.RecommendationController.Candidate(best, "City Pro", 95, 120)));
            var response = service.recommend(request);
            assertThat(response.recommendations()).extracting(RecommendationController.RecommendationItem::scooterId)
                    .containsExactly(best, weak);
            assertThat(response.recommendations().get(0).score()).isGreaterThan(response.recommendations().get(1).score());
            assertThat(response.recommendations().get(0).reason()).isNotBlank();
        } finally {
            registry.close();
        }
    }

    @Test
    void completedAndFailedCallsHaveBoundedTagsAndReleaseActiveGauge() {
        var registry = new SimpleMeterRegistry();
        try {
            var mode = new DiagnosticMode();
            var service = new RecommendationService(mode, registry);
            for (int i = 0; i < 5; i++) {
                service.recommend(new edu.rutmiit.enterprise.recommendation.api.RecommendationController.RecommendationRequest(UUID.randomUUID(), java.util.List.of()));
            }
            mode.change(DiagnosticMode.Mode.FAIL, 30);
            assertThatThrownBy(() -> service.recommend(new edu.rutmiit.enterprise.recommendation.api.RecommendationController.RecommendationRequest(UUID.randomUUID(), java.util.List.of())))
                    .isInstanceOf(ResponseStatusException.class);
            assertThat(registry.get("recommendation.requests").tag("result", "success").counter().count())
                    .isEqualTo(5);
            assertThat(registry.get("recommendation.requests").tag("result", "failure").counter().count())
                    .isEqualTo(1);
            assertThat(registry.get("recommendation.processing").tag("result", "failure").timer().count())
                    .isEqualTo(1);
            assertThat(registry.get("recommendation.active").gauge().value()).isZero();
            assertThat(registry.getMeters()).allSatisfy(meter ->
                    assertThat(meter.getId().getTags()).allSatisfy(tag -> {
                        assertThat(tag.getKey()).isIn("result", "le");
                        if (tag.getKey().equals("result")) {
                            assertThat(tag.getValue()).isIn("success", "failure");
                        } else {
                            // SimpleMeterRegistry представляет две заданные SLO-границы как gauges.
                            assertThat(tag.getValue()).isIn("0.5", "1");
                        }
                    }));
        } finally {
            registry.close();
        }
    }
}
