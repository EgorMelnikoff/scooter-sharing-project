package edu.rutmiit.enterprise.scooter;

import com.sun.net.httpserver.HttpServer;
import edu.rutmiit.enterprise.scooter.api.RecommendationResponse;
import edu.rutmiit.enterprise.scooter.service.RecommendationClient;
import edu.rutmiit.enterprise.scooter.service.RecommendationRetry;
import edu.rutmiit.enterprise.scooter.service.RecommendationProtection;
import edu.rutmiit.enterprise.scooter.config.RecommendationSettings;
import edu.rutmiit.enterprise.scooter.config.ResilienceSettings;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.security.oauth2.client.*;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class RecommendationPayloadTest {
    @Test
    void rankedScooterRecommendationPayloadIsReadable() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/recommendations", exchange -> {
            byte[] body = "{\"scooterId\":\"22222222-2222-4222-8222-222222222222\",\"recommendations\":[{\"scooterId\":\"33333333-3333-4333-8333-333333333333\",\"modelName\":\"City scooter\",\"score\":0.96,\"reason\":\"High charge\",\"distanceMeters\":120,\"batteryLevel\":95}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            var registry = new SimpleMeterRegistry();
            var settings = new RecommendationSettings("http://127.0.0.1:" + server.getAddress().getPort(),
                    Duration.ofMillis(200), Duration.ofMillis(800), Duration.ofMillis(2600),
                    Duration.ofMillis(100), 2, Duration.ZERO, Duration.ofSeconds(1), 0.5);
            var guard = new RecommendationProtection(new RecommendationRetry(settings, registry),
                    new ResilienceSettings(10, 5, 50, Duration.ofSeconds(10), 2, 4, 100, Duration.ofSeconds(1)), registry);
            var clients = mock(OAuth2AuthorizedClientManager.class);
            var registration = ClientRegistration.withRegistrationId("recommendation").clientId("test")
                    .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS).tokenUri("http://localhost/token").build();
            var token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "test-token",
                    Instant.now(), Instant.now().plusSeconds(60));
            when(clients.authorize(any())).thenReturn(new OAuth2AuthorizedClient(registration, "scooter-service", token));
            var client = new RecommendationClient(RestClient.create(settings.baseUrl()), guard, clients);
            var id = UUID.fromString("22222222-2222-4222-8222-222222222222");
            var body = client.recommend(new edu.rutmiit.enterprise.scooter.service.RecommendationRequest(id, java.util.List.of()));
            assertThat(body).isNotNull();
            assertThat(body.recommendations()).hasSize(1);
            assertThat(body.degraded()).isFalse();
        } finally { server.stop(0); }
    }
}
