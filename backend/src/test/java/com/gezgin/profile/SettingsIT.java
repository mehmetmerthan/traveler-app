package com.gezgin.profile;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Settings: static pages, notification preferences, feedback (SET-1, SET-2, BR-15.5, BR-20.5). */
class SettingsIT extends ProfileTestBase {

    private static final String PAGE = "{ staticPage(slug: %s) { slug title body updatedAt } }";
    private static final List<String> TYPES = List.of("NEW_FOLLOWER", "FOLLOW_REQUEST", "FOLLOW_REQUEST_ACCEPTED",
            "CHECKIN_LIKED", "CHECKIN_COMMENTED", "BADGE_EARNED", "CHALLENGE_COMPLETED", "MONTHLY_CHAMPION");

    // ---- static pages ----------------------------------------------------------------------

    @ParameterizedTest(name = "{0} is public and clearly marked in both languages")
    @ValueSource(strings = {"HELP", "PRIVACY_POLICY", "TERMS_OF_USE"})
    void staticPagesAreServedWithoutATokenInBothLanguages_D052(String slug) {
        GraphQlResponse turkish = graphql(PAGE.formatted(slug), Map.of(), null, Map.of("Accept-Language", "tr-TR,tr;q=0.9"));
        GraphQlResponse english = graphql(PAGE.formatted(slug), Map.of(), null, Map.of("Accept-Language", "en-US,en;q=0.8"));

        for (GraphQlResponse response : new GraphQlResponse[] {turkish, english}) {
            assertThat(response.value("$.errors")).isNull();
            assertThat(response.<String>path("$.data.staticPage.slug")).isEqualTo(slug);
            assertThat(response.<String>path("$.data.staticPage.title")).isNotBlank();
            assertThat(response.<String>path("$.data.staticPage.body")).isNotBlank();
            assertThat(response.<String>path("$.data.staticPage.updatedAt")).matches("\\d{4}-\\d{2}-\\d{2}T.*\\.\\d{3}Z");
        }
        assertThat(turkish.<String>path("$.data.staticPage.body"))
                .isNotEqualTo(english.<String>path("$.data.staticPage.body"));
        assertThat(turkish.<String>path("$.data.staticPage.title"))
                .isNotEqualTo(english.<String>path("$.data.staticPage.title"));
        if (!slug.equals("HELP")) {
            assertThat(turkish.<String>path("$.data.staticPage.body")).contains("YER TUTUCU");
            assertThat(english.<String>path("$.data.staticPage.body")).contains("PLACEHOLDER");
        }
    }

    @Test
    void turkishIsTheFallbackWhenTheLanguageIsMissingOrUnsupported_D052() {
        GraphQlResponse none = graphql(PAGE.formatted("PRIVACY_POLICY"));
        GraphQlResponse german = graphql(PAGE.formatted("PRIVACY_POLICY"), Map.of(), null,
                Map.of("Accept-Language", "de-DE,de;q=0.9"));
        GraphQlResponse turkish = graphql(PAGE.formatted("PRIVACY_POLICY"), Map.of(), null,
                Map.of("Accept-Language", "tr"));
        GraphQlResponse englishSecond = graphql(PAGE.formatted("PRIVACY_POLICY"), Map.of(), null,
                Map.of("Accept-Language", "de, en;q=0.5"));

        assertThat(none.<String>path("$.data.staticPage.title")).isEqualTo("Gizlilik Politikası");
        assertThat(german.<String>path("$.data.staticPage.title")).isEqualTo("Gizlilik Politikası");
        assertThat(turkish.<String>path("$.data.staticPage.title")).isEqualTo("Gizlilik Politikası");
        assertThat(englishSecond.<String>path("$.data.staticPage.title")).isEqualTo("Privacy Policy");
    }

    @Test
    void theBodyUsesOnlyTheDocumentedPlainTextFormat_D052() {
        for (String slug : new String[] {"HELP", "PRIVACY_POLICY", "TERMS_OF_USE"}) {
            for (String language : new String[] {"tr", "en"}) {
                GraphQlResponse response = graphql(PAGE.formatted(slug), Map.of(), null, Map.of("Accept-Language", language));
                String body = response.path("$.data.staticPage.body");
                assertThat(body).doesNotContain("\r").doesNotContain("**").doesNotContain("](").doesNotContain("<");
                assertThat(body).startsWith("# ");
                for (String paragraph : body.split("\n\n")) {
                    assertThat(paragraph).isNotBlank();
                }
            }
        }
    }

    // ---- notification preferences ----------------------------------------------------------

    @Test
    void preferencesDefaultToOnForAllEightTypesInAStableOrder_BR15_5() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = graphql("{ notificationPreferences { type pushEnabled } }", user.accessToken());

        List<Map<String, Object>> preferences = response.path("$.data.notificationPreferences");
        assertThat(preferences).extracting(p -> p.get("type")).containsExactlyElementsOf(TYPES);
        assertThat(preferences).extracting(p -> p.get("pushEnabled")).containsOnly(true);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_preference", Integer.class)).isZero();
    }

    @Test
    void anUpdateStoresTheOverrideReturnsAllEightAndIsIdempotent_BR15_5() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        String document = """
                mutation($input: UpdateNotificationPreferenceInput!) { updateNotificationPreference(input: $input)
                  { preferences { type pushEnabled } } }""";

        GraphQlResponse off = graphql(document, Map.of("input", Map.of("type", "BADGE_EARNED", "pushEnabled", false)),
                user.accessToken());
        GraphQlResponse offAgain = graphql(document,
                Map.of("input", Map.of("type", "BADGE_EARNED", "pushEnabled", false)), user.accessToken());
        GraphQlResponse query = graphql("{ notificationPreferences { type pushEnabled } }", user.accessToken());

        for (GraphQlResponse response : new GraphQlResponse[] {off, offAgain}) {
            List<Map<String, Object>> preferences = response.path("$.data.updateNotificationPreference.preferences");
            assertThat(preferences).hasSize(8);
            assertThat(preferences).filteredOn(p -> p.get("pushEnabled").equals(false))
                    .extracting(p -> p.get("type")).containsExactly("BADGE_EARNED");
        }
        assertThat(query.<List<Map<String, Object>>>path("$.data.notificationPreferences"))
                .filteredOn(p -> p.get("pushEnabled").equals(false)).extracting(p -> p.get("type"))
                .containsExactly("BADGE_EARNED");
        // Other users are unaffected.
        assertThat(graphql("{ notificationPreferences { pushEnabled } }", other.accessToken())
                .<List<Boolean>>path("$.data.notificationPreferences[*].pushEnabled")).containsOnly(true);

        GraphQlResponse on = graphql(document, Map.of("input", Map.of("type", "BADGE_EARNED", "pushEnabled", true)),
                user.accessToken());
        assertThat(on.<List<Boolean>>path("$.data.updateNotificationPreference.preferences[*].pushEnabled"))
                .containsOnly(true);
    }

    @Test
    void everyNotificationTypeCanBeSwitched_BR15_1() {
        TestUser user = createSignedInUser();
        String document = """
                mutation($input: UpdateNotificationPreferenceInput!) { updateNotificationPreference(input: $input)
                  { preferences { type pushEnabled } } }""";

        for (String type : TYPES) {
            GraphQlResponse response = graphql(document, Map.of("input", Map.of("type", type, "pushEnabled", false)),
                    user.accessToken());
            assertThat(response.value("$.errors")).as(type).isNull();
        }

        assertThat(graphql("{ notificationPreferences { pushEnabled } }", user.accessToken())
                .<List<Boolean>>path("$.data.notificationPreferences[*].pushEnabled")).containsOnly(false);
    }

    // ---- feedback --------------------------------------------------------------------------

    private GraphQlResponse feedback(String token, String text, String version) {
        return graphql("mutation($input: SendFeedbackInput!) { sendFeedback(input: $input) { success } }",
                Map.of("input", Map.of("text", text, "appVersion", version)), token);
    }

    @Test
    void feedbackIsStoredWithUserTextVersionAndTime_BR20_5() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = feedback(user.accessToken(), "  The map is great  ", " 1.2.3 ");

        assertThat(response.<Boolean>path("$.data.sendFeedback.success")).isTrue();
        Map<String, Object> row = jdbc.queryForMap("SELECT user_id, body, app_version, created_at FROM feedback");
        assertThat(row.get("user_id")).isEqualTo(user.id());
        assertThat(row.get("body")).isEqualTo("The map is great");
        assertThat(row.get("app_version")).isEqualTo("1.2.3");
        assertThat(((java.sql.Timestamp) row.get("created_at")).toInstant()).isEqualTo(clock.instant());
    }

    @Test
    void feedbackLimitsAreEnforced_D052() {
        TestUser user = createSignedInUser();

        assertThat(feedback(user.accessToken(), "x".repeat(2000), "1.0.0").value("$.errors")).isNull();
        // Invalid messages count against the limit too; start each with an empty window.
        rateLimiter.clear();
        GraphQlResponse tooLong = feedback(user.accessToken(), "x".repeat(2001), "1.0.0");
        rateLimiter.clear();
        GraphQlResponse blank = feedback(user.accessToken(), "   ", "1.0.0");
        rateLimiter.clear();
        GraphQlResponse longVersion = feedback(user.accessToken(), "ok", "v".repeat(33));
        GraphQlResponse blankVersion = feedback(user.accessToken(), "ok", " ");
        GraphQlResponse both = feedback(user.accessToken(), "", "");

        for (GraphQlResponse response : new GraphQlResponse[] {tooLong, blank, longVersion, blankVersion, both}) {
            assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        }
        assertThat(both.<List<?>>path("$.errors[0].extensions.fields")).hasSize(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feedback", Integer.class)).isEqualTo(1);
    }

    @Test
    void feedbackIsRateLimitedPerUserWithRetryAfterSeconds_D050() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        for (int i = 0; i < 5; i++) {
            assertThat(feedback(user.accessToken(), "message " + i, "1.0.0").value("$.errors")).isNull();
        }

        GraphQlResponse limited = feedback(user.accessToken(), "one too many", "1.0.0");

        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(limited.<Number>path("$.errors[0].extensions.retryAfterSeconds").longValue())
                .isBetween(1L, 3600L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feedback", Integer.class)).isEqualTo(5);
        assertThat(feedback(other.accessToken(), "fine", "1.0.0").value("$.errors")).isNull();

        clock.advance(Duration.ofHours(1).plusSeconds(1));
        assertThat(feedback(freshToken(user), "after the window", "1.0.0").value("$.errors")).isNull();
    }

    @Test
    void theFeedbackAddressLimitIsCountedFirst_D050() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 30; i++) {
            rateLimiter.hit("feedback-ip:127.0.0.1", 30, Duration.ofHours(1));
        }

        GraphQlResponse limited = feedback(user.accessToken(), "blocked by address", "1.0.0");

        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feedback", Integer.class)).isZero();
    }
}
