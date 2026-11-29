package com.gezgin.common.dev;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.config.DevNetworkGuard;
import com.gezgin.support.IntegrationTestBase;
import com.gezgin.support.SharedPostgres;
import com.gezgin.support.TestMediaDirectory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The development clock control in the {@code dev} profile: the one injected clock is the {@link DevClock}, the paths demand an
 * administrator bearer token (anonymous 401, other roles 403) and a move of the clock reaches the jobs it exists for.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
class DevClockIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

    @LocalServerPort
    int port;

    @Autowired
    Clock clock;

    @Autowired
    org.springframework.context.ApplicationContext context;

    @Autowired
    DevClock devClock;

    @Autowired
    JdbcTemplate jdbc;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.register(registry);
        TestMediaDirectory.register(registry);
    }

    @BeforeEach
    @AfterEach
    void cleanUp() {
        devClock.reset();
        jdbc.update("DELETE FROM monthly_close");
        jdbc.update("DELETE FROM challenge");
        jdbc.update("DELETE FROM user_account WHERE username LIKE 'devclk%'");
    }

    record Account(UUID id, String token) {}

    private Account account(String role) {
        UUID id = UUID.randomUUID();
        UUID family = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        String handle = "devclk" + id.toString().replace("-", "").substring(0, 10);
        jdbc.update("INSERT INTO user_account (id, email, username, password_hash, role, email_verified_at, created_at, updated_at)"
                + " VALUES (?, ?, ?, 'not-a-real-hash', ?, ?, ?, ?)", id, handle + "@test.local", handle, role, now, now, now);
        jdbc.update("INSERT INTO user_profile (user_id, first_name, last_name, language, created_at, updated_at)"
                + " VALUES (?, 'Dev', 'Clock', 'TR', ?, ?)", id, now, now);
        jdbc.update("INSERT INTO user_stats (user_id) VALUES (?)", id);
        jdbc.update("INSERT INTO user_session (id, user_id, family_id, refresh_token_hash, created_at, last_used_at, expires_at)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id, family, UUID.randomUUID().toString().replace("-", ""),
                now, now, now.plusDays(30));
        String token = IntegrationTestBase.signedToken(DevNetworkGuard.PUBLISHED_TOKEN_SECRET, "gezgin", id, family, role,
                clock.instant().plus(Duration.ofMinutes(15)));
        return new Account(id, token);
    }

    private record Reply(int status, String body) {
        JsonNode json() {
            return JSON.readTree(body);
        }
    }

    private Reply call(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        HttpResponse<String> response = HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    @Test
    void theInjectedClockIsTheDevelopmentClock() {
        assertThat(clock).isSameAs(devClock);
    }

    @Test
    void theRestPathsOfTheDevelopmentProfileAreExactlyTheKnownOnes() {
        java.util.Set<String> paths = new java.util.TreeSet<>();
        for (var mapping : context.getBeansOfType(
                org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping.class).values()) {
            for (Object key : mapping.getHandlerMethods().keySet()) {
                if (key instanceof org.springframework.web.servlet.mvc.method.RequestMappingInfo info
                        && info.getPathPatternsCondition() != null) {
                    info.getPathPatternsCondition().getPatternValues().stream().filter(p -> p.startsWith("/dev")).forEach(paths::add);
                }
            }
        }
        assertThat(paths).containsExactly("/dev/clock", "/dev/jobs/run");
    }

    @Test
    void everyDevelopmentPathNeedsAnAdministratorToken() throws Exception {
        String user = account("USER").token();
        String admin = account("ADMIN").token();
        String[][] endpoints = {{"GET", "/dev/clock", null}, {"POST", "/dev/clock", "{\"reset\":true}"},
                {"POST", "/dev/jobs/run", null}};

        for (String[] e : endpoints) {
            assertThat(call(e[0], e[1], null, e[2]).status()).as(e[0] + " " + e[1] + " anonymous").isEqualTo(401);
            assertThat(call(e[0], e[1], "not-a-token", e[2]).status()).as(e[0] + " " + e[1] + " bad token").isEqualTo(401);
            assertThat(call(e[0], e[1], user, e[2]).status()).as(e[0] + " " + e[1] + " ordinary user").isEqualTo(403);
            assertThat(call(e[0], e[1], admin, e[2]).status()).as(e[0] + " " + e[1] + " administrator").isEqualTo(200);
        }
    }

    @Test
    void theClockCanBeSetByInstantByOffsetAndResetAndTheStateIsReported() throws Exception {
        String admin = account("ADMIN").token();
        Instant target = Instant.now().plus(Duration.ofDays(40)).truncatedTo(ChronoUnit.SECONDS);

        Reply set = call("POST", "/dev/clock", admin, "{\"instant\":\"" + target + "\"}");
        assertThat(set.status()).isEqualTo(200);
        assertThat(Instant.parse(set.json().get("now").asString())).isBetween(target, target.plusSeconds(30));
        assertThat(set.json().get("offsetSeconds").asLong()).isBetween(Duration.ofDays(40).toSeconds() - 5,
                Duration.ofDays(40).toSeconds() + 5);
        assertThat(clock.instant()).isAfterOrEqualTo(target);

        // The access token of the administrator was signed 40 days "ago": use a new one at the moved clock.
        String later = account("ADMIN").token();
        Reply state = call("GET", "/dev/clock", later, null);
        assertThat(Instant.parse(state.json().get("realNow").asString())).isBefore(Instant.now().plusSeconds(5));
        assertThat(state.json().get("offsetSeconds").asLong()).isEqualTo(devClock.offset().toSeconds());

        assertThat(call("POST", "/dev/clock", later, "{\"offsetSeconds\":-3600}").json().get("offsetSeconds").asLong())
                .isEqualTo(-3600);
        assertThat(clock.instant()).isBefore(Instant.now().minusSeconds(3500));

        String back = account("ADMIN").token();
        assertThat(call("POST", "/dev/clock", back, "{\"reset\":true}").json().get("offsetSeconds").asLong()).isZero();
        assertThat(clock.instant()).isBetween(Instant.now().minusSeconds(5), Instant.now().plusSeconds(5));
    }

    @Test
    void aBadRequestChangesNothing() throws Exception {
        String admin = account("ADMIN").token();
        assertThat(call("POST", "/dev/clock", admin, "{}").status()).isEqualTo(400);
        assertThat(call("POST", "/dev/clock", admin, "{\"instant\":\"yesterday\"}").status()).isEqualTo(400);
        assertThat(call("POST", "/dev/clock", admin, "{\"instant\":\"2030-01-01T00:00:00Z\",\"reset\":true}").status())
                .isEqualTo(400);
        assertThat(devClock.offset()).isZero();
    }

    @Test
    void anAccessTokenExpiresWithTheDevelopmentClock() throws Exception {
        String admin = account("ADMIN").token();
        assertThat(call("GET", "/dev/clock", admin, null).status()).isEqualTo(200);

        devClock.setOffset(Duration.ofHours(1));

        assertThat(call("GET", "/dev/clock", admin, null).status()).as("the token lived 15 minutes").isEqualTo(401);
    }

    @Test
    void theJobsRunAtTheMovedClock_BR11_BR9() throws Exception {
        String admin = account("ADMIN").token();
        YearMonth previous = YearMonth.now(ISTANBUL).minusMonths(1);
        Account earner = account("USER");
        jdbc.update("INSERT INTO user_monthly_points (user_id, month, points, last_changed_at) VALUES (?, ?, 40, ?)", earner.id(),
                previous.toString(), OffsetDateTime.ofInstant(previous.atDay(10).atStartOfDay(ISTANBUL).toInstant(), ZoneOffset.UTC));

        Reply first = call("POST", "/dev/jobs/run", admin, null);
        assertThat(first.status()).isEqualTo(200);
        List<String> closed = first.json().get("closedMonths").valueStream().map(JsonNode::asString).toList();
        assertThat(closed).contains(previous.toString());
        assertThat(first.json().get("challengeInstancesCreated").asInt()).as("the current month's instances").isPositive();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM monthly_close WHERE month = ?", Integer.class, previous.toString()))
                .isEqualTo(1);

        Reply again = call("POST", "/dev/jobs/run", admin, null);
        assertThat(again.json().get("closedMonths").size()).as("a closed month is not closed twice").isZero();
        assertThat(again.json().get("challengeInstancesCreated").asInt()).isZero();

        // Forty days later the current month has ended too: it is closed and the next month has its instances.
        devClock.setOffset(Duration.ofDays(40));
        String lateAdmin = account("ADMIN").token();
        Reply moved = call("POST", "/dev/jobs/run", lateAdmin, null);
        assertThat(moved.json().get("closedMonths").valueStream().map(JsonNode::asString).toList())
                .contains(YearMonth.now(ISTANBUL).toString());
        assertThat(moved.json().get("challengeInstancesCreated").asInt()).isPositive();
    }
}
