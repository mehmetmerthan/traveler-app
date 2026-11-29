package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * ADM-2, ADM-9, BR-7.1, BR-20.3: badges created and changed through the admin API. The engine reads the definitions on every
 * evaluation, so a badge created in the running application is earned by the next check-in with nothing to restart or reset.
 */
class AdminBadgesIT extends AdminTestBase {

    static final String BADGE = """
            id code group tier ruleType rule { lat lng radiusMeters countryCode provinceCode adminArea n fromHour toHour
            categories rank } rewardPoints effectiveRewardPoints artworkKey inCollection active sortOrder nameTr nameEn
            descriptionTr descriptionEn earnedCount""";

    static final String CREATE = "mutation($input: AdminCreateBadgeInput!) { adminCreateBadge(input: $input) { " + BADGE + " } }";
    static final String UPDATE = "mutation($input: AdminUpdateBadgeInput!) { adminUpdateBadge(input: $input) { " + BADGE + " } }";

    static Map<String, Object> badge(String code, String group, String ruleType, Map<String, Object> params) {
        Map<String, Object> input = new HashMap<>();
        input.put("code", code);
        input.put("group", group);
        input.put("rule", Map.of("type", ruleType, "params", params));
        input.put("nameTr", code + " tr");
        input.put("nameEn", code + " en");
        input.put("descriptionTr", "tr " + code);
        input.put("descriptionEn", "en " + code);
        return input;
    }

    private UUID create(Map<String, Object> input) {
        GraphQlResponse response = adminOk(CREATE, Map.of("input", input));
        return UUID.fromString(response.path("$.data.adminCreateBadge.id"));
    }

    private static List<String> codes(GraphQlResponse checkIn) {
        return checkIn.path("$.data.createCheckIn.newBadges[*].code");
    }

    // ---- ADM-9 ------------------------------------------------------------------------------------------

    @Test
    void aBadgeCreatedThroughTheApiIsEarnedByTheNextCheckInWithoutAnyReset_ADM9() {
        TestUser user = createSignedInUser();
        UUID place = place();
        double[] at = {ISTANBUL_LAT, ISTANBUL_LNG};
        Map<String, Object> landmark = badge("TEST_ADM9_ZONE", "LANDMARK", "LANDMARK_ZONE",
                Map.of("lat", at[0], "lng", at[1], "radiusMeters", 300));
        landmark.put("rewardPoints", 7);
        landmark.put("artworkKey", "test-adm9-zone");
        UUID zoneBadge = create(landmark);
        UUID countBadge = create(badge("TEST_ADM9_COUNT", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 1)));

        assertThat(audit("BADGE_CREATE")).isEqualTo(2);
        // The definition is visible to the engine at once: nothing is cached, nothing is restarted.
        GraphQlResponse result = checkIn(user, place);
        assertThat(result.value("$.errors")).as(result.body()).isNull();
        assertThat(codes(result)).contains("TEST_ADM9_ZONE", "TEST_ADM9_COUNT");
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id IN (?, ?)", user.id(), zoneBadge,
                countBadge)).isEqualTo(2);
        // The override of the landmark badge was awarded, the default of the tier (50) for the other one.
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'BADGE_STANDARD' AND amount = 7",
                user.id())).isEqualTo(1);
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", user.id())).isGreaterThanOrEqualTo(2);
        assertThat(adminOk("{ adminBadges { code earnedCount } }", Map.of()).<List<Map<String, Object>>>path("$.data.adminBadges"))
                .anySatisfy(row -> {
                    assertThat(row.get("code")).isEqualTo("TEST_ADM9_ZONE");
                    assertThat(row.get("earnedCount")).isEqualTo(1);
                });
    }

    @Test
    void aBadgeChangedThroughTheApiAppliesFromTheNextEvaluationAndEarnedBadgesStay_BR7_5() {
        TestUser user = createSignedInUser();
        UUID badge = create(badge("TEST_ADM_RULE", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 2)));

        assertThat(codes(checkIn(user, place()))).doesNotContain("TEST_ADM_RULE");
        // Lower the bar to one place: the user already has one, the next check-in evaluates the new rule.
        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "rule",
                Map.of("type", "DISTINCT_PLACES", "params", Map.of("n", 1)))));
        GraphQlResponse second = checkIn(user, place("Second " + UUID.randomUUID(), ISTANBUL_LAT + 0.02, ISTANBUL_LNG));
        assertThat(codes(second)).contains("TEST_ADM_RULE");

        // Raising the bar later takes nothing away.
        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "rule",
                Map.of("type", "DISTINCT_PLACES", "params", Map.of("n", 50)))));
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id = ?", user.id(), badge)).isEqualTo(1);
        assertThat(audit("BADGE_UPDATE")).isEqualTo(2);
    }

    // ---- validation: the engine's own parser decides --------------------------------------------------------

    @Test
    void aDefinitionThatTheEngineCouldNotReadIsRefusedWithTheOffendingField_ADM2() {
        Map<String, Object> zoneOutOfRange = badge("TEST_BAD_ZONE", "LANDMARK", "LANDMARK_ZONE",
                Map.of("lat", 91.0, "lng", 29.0, "radiusMeters", 200));
        assertThat(violations(admin(CREATE, Map.of("input", zoneOutOfRange)))).containsExactly("rule.params.lat/Invalid");

        Map<String, Object> zeroCount = badge("TEST_BAD_N", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 0));
        assertThat(violations(admin(CREATE, Map.of("input", zeroCount)))).containsExactly("rule.params.n/Invalid");

        Map<String, Object> sameHours = badge("TEST_BAD_HOURS", "ACHIEVEMENT", "NIGHT_CHECKINS",
                Map.of("n", 3, "fromHour", 5, "toHour", 5));
        assertThat(violations(admin(CREATE, Map.of("input", sameHours)))).containsExactly("rule.params.toHour/Invalid");

        Map<String, Object> noCategories = badge("TEST_BAD_CATS", "ACHIEVEMENT", "CATEGORY_DISTINCT_PLACES", Map.of("n", 3));
        assertThat(violations(admin(CREATE, Map.of("input", noCategories)))).containsExactly("rule.params.categories/Invalid");

        Map<String, Object> foreignKey = badge("TEST_BAD_KEY", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 3, "rank", 1));
        assertThat(violations(admin(CREATE, Map.of("input", foreignKey)))).containsExactly("rule.params.rank/NotUsed");

        Map<String, Object> city = badge("TEST_BAD_CITY", "CITY", "CITY_VISIT", Map.of("countryCode", "TR"));
        assertThat(violations(admin(CREATE, Map.of("input", city)))).containsExactly("rule.params.provinceCode/Invalid");
        assertThat(count("SELECT count(*) FROM badge WHERE code LIKE 'TEST\\_BAD\\_%'")).isZero();
        assertThat(audit("BADGE_CREATE")).isZero();
    }

    @Test
    void theGroupTheCodeTheArtworkAndTheTextsAreValidated_ADM2() {
        Map<String, Object> wrongGroup = badge("TEST_BAD_GROUP", "CITY", "DISTINCT_PLACES", Map.of("n", 3));
        assertThat(violations(admin(CREATE, Map.of("input", wrongGroup)))).containsExactly("rule.type/NotAllowed");

        Map<String, Object> monthly = badge("TEST_BAD_MONTHLY", "MONTHLY", "MONTHLY_RANK", Map.of("rank", 1));
        assertThat(violations(admin(CREATE, Map.of("input", monthly)))).contains("group/NotAllowed");

        Map<String, Object> lowerCode = badge("test_lower", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 3));
        assertThat(violations(admin(CREATE, Map.of("input", lowerCode)))).containsExactly("code/Format");

        Map<String, Object> artwork = badge("TEST_BAD_ART", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 3));
        artwork.put("artworkKey", "Not_Valid");
        assertThat(violations(admin(CREATE, Map.of("input", artwork)))).containsExactly("artworkKey/Format");

        Map<String, Object> texts = badge("TEST_BAD_TEXT", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 3));
        texts.put("nameTr", "  ");
        texts.put("descriptionEn", "x".repeat(401));
        texts.put("rewardPoints", -1);
        assertThat(violations(admin(CREATE, Map.of("input", texts))))
                .containsExactlyInAnyOrder("nameTr/NotBlank", "descriptionEn/Size", "rewardPoints/Range");

        create(badge("TEST_DUP", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 3)));
        assertThat(violations(admin(CREATE, Map.of("input", badge("TEST_DUP", "ACHIEVEMENT", "DISTINCT_PLACES",
                Map.of("n", 4)))))).containsExactly("code/Taken");

        Map<String, Object> control = badge("TEST_CTRL", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 3));
        control.put("nameEn", "bad\u0000name");
        assertThat(violations(admin(CREATE, Map.of("input", control)))).contains("nameEn/Characters");
    }

    @Test
    void anUnknownOrMalformedBadgeIdIsRejected_ADM2() {
        assertThat(admin(UPDATE, Map.of("input", Map.of("id", UUID.randomUUID().toString(), "active", false))).errorCode())
                .isEqualTo("NOT_FOUND");
        assertThat(admin(UPDATE, Map.of("input", Map.of("id", "not-a-uuid", "active", false))).errorCode())
                .isEqualTo("VALIDATION_FAILED");
    }

    // ---- reward, tier, collection ---------------------------------------------------------------------

    @Test
    void theRewardOverrideAndTheTierDefaultAreEditable_BR4_5() {
        UUID badge = create(badge("TEST_ADM_REWARD", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 9)));
        GraphQlResponse created = adminOk("{ adminBadges { code rewardPoints effectiveRewardPoints tier } }", Map.of());
        List<Map<String, Object>> rows = created.path("$.data.adminBadges");
        Map<String, Object> row = rows.stream().filter(r -> "TEST_ADM_REWARD".equals(r.get("code"))).findFirst().orElseThrow();
        assertThat(row.get("rewardPoints")).isNull();
        assertThat(row.get("effectiveRewardPoints")).isEqualTo(50);

        GraphQlResponse special = adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "tier", "SPECIAL")));
        assertThat((Integer) special.path("$.data.adminUpdateBadge.effectiveRewardPoints")).isEqualTo(100);
        GraphQlResponse override = adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "rewardPoints", 12)));
        assertThat((Integer) override.path("$.data.adminUpdateBadge.effectiveRewardPoints")).isEqualTo(12);
        GraphQlResponse cleared = adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "useTierReward", true)));
        assertThat(cleared.value("$.data.adminUpdateBadge.rewardPoints")).isNull();
        assertThat((Integer) cleared.path("$.data.adminUpdateBadge.effectiveRewardPoints")).isEqualTo(100);
        assertThat(violations(admin(UPDATE, Map.of("input", Map.of("id", badge.toString(), "useTierReward", true,
                "rewardPoints", 3))))).containsExactly("rewardPoints/Conflict");
    }

    // ---- earnedCount after a deactivation (the decision of P6-01) -----------------------------------------

    @Test
    void deactivatingOrReactivatingABadgeCorrectsTheCounterOfItsHoldersAndRevokesNothing_D074() {
        TestUser holder = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID badge = create(badge("TEST_ADM_COUNTED", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 1)));
        checkInOk(holder, place());
        long before = count("SELECT badge_count FROM user_stats WHERE user_id = ?", holder.id());
        long untouched = count("SELECT badge_count FROM user_stats WHERE user_id = ?", other.id());
        assertThat(count("SELECT count(*) FROM earned_badge WHERE badge_id = ?", badge)).isEqualTo(1);

        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "active", false)));
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", holder.id())).isEqualTo(before - 1);
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", other.id())).isEqualTo(untouched);
        assertThat(count("SELECT count(*) FROM earned_badge WHERE badge_id = ?", badge)).as("never revoked").isEqualTo(1);
        // The collection the holder sees agrees with the counter: earnedCount counts the active collection only.
        GraphQlResponse collection = graphql("""
                query($id: ID!) { badgeCollection(userId: $id) { earnedCount totalCount badges { isEarned badge { code } } } }""",
                Map.of("id", holder.id().toString()), token(holder));
        assertThat((Integer) collection.path("$.data.badgeCollection.earnedCount"))
                .isEqualTo(collection.<List<Boolean>>path("$.data.badgeCollection.badges[*].isEarned").stream()
                        .filter(Boolean::booleanValue).toList().size());
        // A badge that is off is not evaluated: another user does not earn it.
        assertThat(codes(checkIn(other, place()))).doesNotContain("TEST_ADM_COUNTED");

        // Putting it on again restores the count; an update that changes nothing about it leaves the counter alone.
        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "active", true)));
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", holder.id())).isEqualTo(before);
        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "nameEn", "Renamed")));
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", holder.id())).isEqualTo(before);
        // Leaving the collection counts like a deactivation.
        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "inCollection", false)));
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", holder.id())).isEqualTo(before - 1);
        // Both off, then one back on: still outside.
        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "active", false)));
        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "active", true)));
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", holder.id())).isEqualTo(before - 1);
    }

    // ---- the zone of a landmark has one source (D-080) --------------------------------------------------

    @Test
    void aLandmarkZoneEditMovesTheBadgeAndWhatGrantsABadgeTogether_D080() {
        UUID near = place("Near " + UUID.randomUUID(), 40.5000, 30.5000);
        UUID far = place("Far " + UUID.randomUUID(), 40.6000, 30.6000);
        String query = "query($id: ID!) { place(id: $id) { grantsBadge } }";
        TestUser viewer = createSignedInUser();
        assertThat(as(viewer, query, Map.of("id", near.toString())).<Boolean>path("$.data.place.grantsBadge")).isFalse();

        UUID badge = create(badge("TEST_ADM_ZONE", "LANDMARK", "LANDMARK_ZONE",
                Map.of("lat", 40.5000, "lng", 30.5000, "radiusMeters", 500)));
        assertThat(as(viewer, query, Map.of("id", near.toString())).<Boolean>path("$.data.place.grantsBadge")).isTrue();
        assertThat(as(viewer, query, Map.of("id", far.toString())).<Boolean>path("$.data.place.grantsBadge")).isFalse();

        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "rule",
                Map.of("type", "LANDMARK_ZONE", "params", Map.of("lat", 40.6000, "lng", 30.6000, "radiusMeters", 500)))));
        assertThat(as(viewer, query, Map.of("id", near.toString())).<Boolean>path("$.data.place.grantsBadge")).isFalse();
        assertThat(as(viewer, query, Map.of("id", far.toString())).<Boolean>path("$.data.place.grantsBadge")).isTrue();
        // The engine and the place rule read the same row: a check-in at the new zone earns the badge.
        assertThat(codes(checkIn(createSignedInUser(), far))).contains("TEST_ADM_ZONE");

        // An inactive landmark badge grants nothing, exactly as it is not offered.
        adminOk(UPDATE, Map.of("input", Map.of("id", badge.toString(), "active", false)));
        assertThat(as(viewer, query, Map.of("id", far.toString())).<Boolean>path("$.data.place.grantsBadge")).isFalse();
    }

    @Test
    void theSeededLandmarksStillGrantBadgesFromTheirBadgeRows_D080() {
        TestUser viewer = createSignedInUser();
        UUID topkapi = jdbc.queryForObject("SELECT id FROM place WHERE provider = 'SEED' AND external_id = 'LM_TOPKAPI'", UUID.class);
        assertThat(as(viewer, "query($id: ID!) { place(id: $id) { grantsBadge } }", Map.of("id", topkapi.toString()))
                .<Boolean>path("$.data.place.grantsBadge")).isTrue();
    }
}
