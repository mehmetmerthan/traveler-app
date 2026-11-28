package com.gezgin.support;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.gezgin.common.settings.RuntimeSettings;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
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

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.register(registry);
    }

    @BeforeEach
    void resetState() {
        clock.reset();
        cleanDatabase();
        settings.invalidate();
    }

    /** Deletes test-created rows. Never touches flyway_schema_history or seeded reference data. */
    protected void cleanDatabase() {
        jdbc.update("DELETE FROM app_config");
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

    /** A valid HS256 access token for {@code userId}, expiring 15 minutes after the test clock. */
    protected String accessToken(UUID userId) {
        return signedToken(TEST_TOKEN_SECRET, "gezgin", userId, "USER", clock.instant().plus(Duration.ofMinutes(15)));
    }

    public static String signedToken(String secret, String issuer, UUID userId, String role, Instant expiresAt) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(userId.toString())
                    .issuer(issuer)
                    .claim("role", role)
                    .expirationTime(Date.from(expiresAt))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
