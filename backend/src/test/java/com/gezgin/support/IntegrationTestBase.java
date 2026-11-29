package com.gezgin.support;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.gezgin.common.mail.InMemoryMailSender;
import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.common.settings.RuntimeSettings;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base of integration tests: the full application on a random port, a real PostgreSQL (shared
 * Testcontainers instance, migrations applied from scratch), real HTTP calls and real security.
 * The {@code probe} profile adds test-only GraphQL fields (see {@code graphql-test/probe.graphqls}).
 *
 * <p>Isolation: the clock is reset and runtime-setting overrides are deleted before every test.
 * Tests that add data in later tasks must extend {@link #cleanDatabase()}; it never touches the
 * Flyway history or seeded reference tables.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"test", "probe"})
@Import({TestClockConfig.class})
public abstract class IntegrationTestBase {

    /** Must equal {@code gezgin.token.secret} of application-test.yml. */
    public static final String TEST_TOKEN_SECRET = "test-only-token-signing-key-not-a-secret-0123456789";

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    protected int port;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected RuntimeSettings settings;

    @Autowired
    protected RateLimiter rateLimiter;

    @Autowired
    protected InMemoryMailSender mailbox;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.register(registry);
        TestMediaDirectory.register(registry);
    }

    @BeforeEach
    void resetState() {
        clock.reset();
        rateLimiter.clear();
        mailbox.clear();
        cleanDatabase();
        settings.invalidate();
    }

    /** Deletes test-created rows. Never touches flyway_schema_history or seeded reference data. */
    protected void cleanDatabase() {
        jdbc.update("DELETE FROM app_config");
        // Profile, statistics, sessions and codes go with the account (ON DELETE CASCADE).
        jdbc.update("DELETE FROM user_account");
        // Finalized months are not user data: a test that closes a month must not leak it into the next test.
        jdbc.update("DELETE FROM monthly_close");
        // Badges: earned rows went with the accounts; a test may add its own definitions (code TEST_*) or deactivate seeded
        // ones, so the catalog returns to its seeded state here.
        jdbc.update("DELETE FROM badge WHERE code LIKE 'TEST\\_%'");
        jdbc.update("UPDATE badge SET active = TRUE WHERE NOT active");
        // A test may edit a point rule; the seeded amounts (V13, SEED_CATALOG section 2) are restored here.
        jdbc.update("UPDATE point_rule SET amount = CASE code WHEN 'CHECKIN_BASE' THEN 10 WHEN 'FIRST_VISIT_PLACE' THEN 15"
                + " WHEN 'CHECKIN_WITH_PHOTO' THEN 5 WHEN 'FIRST_VISIT_CITY' THEN 50 WHEN 'FIRST_VISIT_COUNTRY' THEN 100"
                + " WHEN 'BADGE_STANDARD' THEN 50 WHEN 'BADGE_SPECIAL' THEN 100 END");
        // Places added by tests (visits went with the accounts); the seeded landmarks stay.
        jdbc.update("DELETE FROM place WHERE NOT (provider = 'SEED' AND external_id LIKE 'LM\\_%')");
    }

    protected String baseUrl() {
        return "http://127.0.0.1:" + port;
    }

    protected GraphQlResponse graphql(String query) {
        return graphql(query, Map.of(), null);
    }

    protected GraphQlResponse graphql(String query, String bearerToken) {
        return graphql(query, Map.of(), bearerToken);
    }

    protected GraphQlResponse graphql(String query, Map<String, Object> variables, String bearerToken) {
        return graphql(query, variables, bearerToken, Map.of());
    }

    protected GraphQlResponse graphql(
            String query, Map<String, Object> variables, String bearerToken, Map<String, String> extraHeaders) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("query", query);
        payload.put("variables", variables);
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl() + "/graphql"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(payload), StandardCharsets.UTF_8));
        if (bearerToken != null) {
            request.header("Authorization", "Bearer " + bearerToken);
        }
        extraHeaders.forEach(request::header);
        return GraphQlResponse.of(send(request.build()));
    }

    /** A plain HTTP GET, for health and denied paths. */
    protected GraphQlResponse get(String path) {
        return GraphQlResponse.of(send(HttpRequest.newBuilder(URI.create(baseUrl() + path)).GET().build()));
    }

    private static HttpResponse<String> send(HttpRequest request) {
        try {
            return HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("HTTP call failed", e);
        }
    }

    /** An account with a live session, inserted directly (no sign-in flow) for tests of other features. */
    public record TestUser(UUID id, UUID sessionId, String accessToken) {}

    protected TestUser createSignedInUser() {
        return createSignedInUser("USER");
    }

    /** Inserts a verified account with profile, statistics and one live session, and signs a token for it. */
    protected TestUser createSignedInUser(String role) {
        UUID id = UUID.randomUUID();
        UUID family = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        String handle = "u" + id.toString().replace("-", "").substring(0, 12);
        jdbc.update("""
                INSERT INTO user_account (id, email, username, password_hash, role, email_verified_at, created_at, updated_at)
                VALUES (?, ?, ?, 'not-a-real-hash', ?, ?, ?, ?)
                """, id, handle + "@test.local", handle, role, now, now, now);
        jdbc.update("INSERT INTO user_profile (user_id, first_name, last_name, language, created_at, updated_at)"
                + " VALUES (?, 'Test', 'User', 'TR', ?, ?)", id, now, now);
        jdbc.update("INSERT INTO user_stats (user_id) VALUES (?)", id);
        jdbc.update("""
                INSERT INTO user_session (id, user_id, family_id, refresh_token_hash, created_at, last_used_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), id, family, UUID.randomUUID().toString().replace("-", ""), now, now,
                now.plusDays(30));
        String token = signedToken(TEST_TOKEN_SECRET, "gezgin", id, family, role,
                clock.instant().plus(Duration.ofMinutes(15)));
        return new TestUser(id, family, token);
    }

    /** A valid HS256 access token for {@code userId}, expiring 15 minutes after the test clock. */
    protected String accessToken(UUID userId) {
        return signedToken(TEST_TOKEN_SECRET, "gezgin", userId, "USER", clock.instant().plus(Duration.ofMinutes(15)));
    }

    public static String signedToken(String secret, String issuer, UUID userId, String role, Instant expiresAt) {
        return signedToken(secret, issuer, userId, null, role, expiresAt);
    }

    /** A signed token with the given session id claim (null leaves the claim out). */
    public static String signedToken(
            String secret, String issuer, UUID userId, UUID sessionId, String role, Instant expiresAt) {
        try {
            JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                    .subject(userId.toString())
                    .issuer(issuer)
                    .claim("role", role)
                    .expirationTime(Date.from(expiresAt));
            if (sessionId != null) {
                builder.claim("sid", sessionId.toString());
            }
            JWTClaimsSet claims = builder.build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
