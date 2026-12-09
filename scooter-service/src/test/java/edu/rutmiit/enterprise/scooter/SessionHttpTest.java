package edu.rutmiit.enterprise.scooter;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "app.outbox.enabled=false"})
@ActiveProfiles("session-auth")
@Testcontainers(disabledWithoutDocker = true)
class SessionHttpTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @LocalServerPort
    int port;

    @Test
    void loginRequiresCsrfAndWrongPasswordDoesNotAuthenticate() throws Exception {
        Browser browser = new Browser();
        assertThat(browser.post("/login", "username=fleet_manager&password=fleet_manager",
                "application/x-www-form-urlencoded", null).statusCode()).isEqualTo(403);
        var page = browser.get("/login");
        var match = Pattern.compile("name=\"_csrf\" type=\"hidden\" value=\"([^\"]+)\"")
                .matcher(page.body());
        assertThat(match.find()).isTrue();
        var failed = browser.post("/login", "username=fleet_manager&password=wrong&_csrf="
                + URLEncoder.encode(match.group(1), StandardCharsets.UTF_8),
                "application/x-www-form-urlencoded", null);
        assertThat(failed.statusCode()).isEqualTo(302);
        assertThat(failed.headers().firstValue("location").orElseThrow()).endsWith("/login?error");
        assertThat(browser.get("/api/scooters").statusCode()).isEqualTo(302);
    }

    @Test
    void csrfBelongsToItsSessionAndLogoutCannotBeForged() throws Exception {
        Browser fleet_manager = new Browser();
        fleet_manager.login("fleet_manager");
        Browser customer = new Browser();
        customer.login("student");
        assertThat(fleet_manager.post("/api/parking_zones", "{\"name\":\"Other session token\"}",
                "application/json", customer.token()).statusCode()).isEqualTo(403);
        assertThat(fleet_manager.post("/logout", "", "application/x-www-form-urlencoded", null)
                .statusCode()).isEqualTo(403);
        assertThat(fleet_manager.get("/api/scooters").statusCode()).isEqualTo(200);
        assertThat(fleet_manager.post("/logout", "", "application/x-www-form-urlencoded", fleet_manager.token())
                .statusCode()).isEqualTo(302);
        customer.post("/logout", "", "application/x-www-form-urlencoded", customer.token());
    }

    @Test
    void lessonRequestsEnforceAuthenticationCsrfRolesAndLogout() throws Exception {
        Browser fleet_manager = new Browser();
        var anonymous = fleet_manager.get("/api/scooters");
        assertThat(anonymous.statusCode()).isEqualTo(302);
        assertThat(anonymous.headers().firstValue("location").orElseThrow()).endsWith("/login");
        fleet_manager.login("fleet_manager");
        assertThat(fleet_manager.get("/api/scooters").statusCode()).isEqualTo(200);
        String fleet_managerToken = fleet_manager.token();
        assertThat(fleet_manager.post("/api/parking_zones", "{\"name\":\"HTTP Test ParkingZone\"}",
                "application/json", fleet_managerToken).statusCode()).isEqualTo(201);
        assertThat(fleet_manager.post("/api/parking_zones", "{\"name\":\"Missing CSRF\"}",
                "application/json", null).statusCode()).isEqualTo(403);
        assertThat(fleet_manager.post("/api/parking_zones", "{\"name\":\"Wrong CSRF\"}",
                "application/json", "incorrect-token").statusCode()).isEqualTo(403);

        Browser customer = new Browser();
        customer.login("student");
        assertThat(customer.get("/api/scooters").statusCode()).isEqualTo(200);
        assertThat(customer.post("/api/parking_zones", "{\"name\":\"Forbidden ParkingZone\"}",
                "application/json", customer.token()).statusCode()).isEqualTo(403);

        String oldId = fleet_manager.cookie("JSESSIONID");
        assertThat(fleet_manager.post("/logout", "", "application/x-www-form-urlencoded",
                fleet_manager.token()).statusCode()).isEqualTo(302);
        assertThat(fleet_manager.get("/api/scooters").statusCode()).isEqualTo(302);
        try (HttpClient replay = HttpClient.newHttpClient()) {
            var response = replay.send(HttpRequest.newBuilder(uri("/api/scooters"))
                    .header("Cookie", "JSESSIONID=" + oldId).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(302);
            assertThat(response.headers().firstValue("location").orElseThrow()).endsWith("/login");
        }
    }

    @Test
    void newLoginExpiresPreviousSessionAndLogoutAllowsAnotherLogin() throws Exception {
        Browser first = new Browser();
        first.login("fleet_manager");
        Browser second = new Browser();
        second.login("fleet_manager");
        var expired = first.get("/api/scooters");
        // The default expiration strategy returns a message, not protected JSON.
        assertThat(expired.body()).contains("session has been expired");
        assertThat(second.get("/api/scooters").statusCode()).isEqualTo(200);
        assertThat(second.post("/logout", "", "application/x-www-form-urlencoded",
                second.token()).statusCode()).isEqualTo(302);
        Browser third = new Browser();
        third.login("fleet_manager");
        assertThat(third.get("/api/scooters").statusCode()).isEqualTo(200);
        third.post("/logout", "", "application/x-www-form-urlencoded", third.token());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private class Browser {
        final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(uri(path)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, String body, String type, String token) throws Exception {
            var request = HttpRequest.newBuilder(uri(path)).header("Content-Type", type);
            if (token != null) request.header("X-CSRF-TOKEN", token);
            return client.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        void login(String user) throws Exception {
            var page = get("/login");
            assertThat(page.statusCode()).isEqualTo(200);
            var match = Pattern.compile("name=\"_csrf\" type=\"hidden\" value=\"([^\"]+)\"")
                    .matcher(page.body());
            assertThat(match.find()).isTrue();
            String beforeLogin = cookie("JSESSIONID");
            String beforeLoginToken = match.group(1);
            var response = post("/login", "username=" + user + "&password=" + user + "&_csrf="
                    + URLEncoder.encode(match.group(1), StandardCharsets.UTF_8),
                    "application/x-www-form-urlencoded", null);
            assertThat(response.statusCode()).isEqualTo(302);
            assertThat(response.headers().firstValue("location").orElseThrow()).endsWith("/api/scooters");
            assertThat(response.headers().allValues("set-cookie").toString())
                    .contains("JSESSIONID=", "HttpOnly", "SameSite=Lax");
            assertThat(cookie("JSESSIONID")).isNotEqualTo(beforeLogin);
            assertThat(post("/api/parking_zones", "{\"name\":\"Old token\"}",
                    "application/json", beforeLoginToken).statusCode()).isEqualTo(403);
        }

        String token() throws Exception {
            var response = get("/csrf");
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
            assertThat(response.body()).contains("X-CSRF-TOKEN");
            assertThat(cookies.getCookieStore().getCookies()).noneMatch(c -> c.getName().equals("XSRF-TOKEN"));
            var match = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(response.body());
            assertThat(match.find()).isTrue();
            return match.group(1);
        }

        String cookie(String name) {
            return cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> cookie.getName().equals(name)).findFirst().orElseThrow().getValue();
        }
    }
}
