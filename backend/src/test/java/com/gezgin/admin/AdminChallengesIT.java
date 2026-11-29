package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * ADM-3, ADM-9, BR-9.1, BR-9.3: challenge templates and one-off instances created through the admin API. The generation and the
 * engine read the rows, so a template or an instance created in the running application is advanced by the next check-in.
 */
class AdminChallengesIT extends AdminTestBase {

    static final String TEMPLATE = """
            id code ruleType target fromHour toHour categories rewardPoints rewardBadgeId recurrence active nameTr nameEn""";
    static final String CREATE = "mutation($input: AdminCreateChallengeTemplateInput!) { adminCreateChallengeTemplate(input: $input) { "
            + TEMPLATE + " } }";
    static final String UPDATE = "mutation($input: AdminUpdateChallengeTemplateInput!) { adminUpdateChallengeTemplate(input: $input) { "
            + TEMPLATE + " } }";
    static final String INSTANCE = """
            id templateId templateCode periodKey titleTr titleEn ruleType target rewardPoints rewardBadgeId startsAt endsAt
            participants completions""";
    static final String CREATE_INSTANCE = "mutation($input: AdminCreateChallengeInput!) { adminCreateChallenge(input: $input) { "
            + INSTANCE + " } }";

    static Map<String, Object> template(String code, String type, int target, Map<String, Object> extraRule) {
        Map<String, Object> rule = new HashMap<>(extraRule);
        rule.put("type", type);
        rule.put("target", target);
        Map<String, Object> input = new HashMap<>();
        input.put("code", code);
        input.put("rule", rule);
        input.put("nameTr", code + " tr");
        input.put("nameEn", code + " en");
        return input;
    }

    private UUID createTemplate(Map<String, Object> input) {
        return UUID.fromString(adminOk(CREATE, Map.of("input", input)).path("$.data.adminCreateChallengeTemplate.id"));
    }

    private static List<String> ids(GraphQlResponse response, String path) {
        return response.path(path);
    }

    // ---- ADM-9 ------------------------------------------------------------------------------------------

    @Test
    void aTemplateCreatedThroughTheApiGetsItsInstanceAndTheNextCheckInsAdvanceItWithoutAnyReset_ADM9() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = template("TEST_ADM9_TOTAL", "TOTAL_CHECKINS", 2, Map.of());
        input.put("rewardPoints", 33);
        GraphQlResponse created = adminOk(CREATE, Map.of("input", input));
        UUID templateId = UUID.fromString(created.path("$.data.adminCreateChallengeTemplate.id"));
        assertThat(audit("CHALLENGE_TEMPLATE_CREATE")).isEqualTo(1);

        // The monthly instance of the current month exists at once (the generation ran in the same transaction).
        GraphQlResponse instances = adminOk("query($t: ID) { adminChallenges(templateId: $t) { edges { node { " + INSTANCE
                + " } } } }", Map.of("t", templateId.toString()));
        assertThat(instances.<List<Object>>path("$.data.adminChallenges.edges")).hasSize(1);
        assertThat((String) instances.path("$.data.adminChallenges.edges[0].node.periodKey")).isEqualTo("2026-01");

        GraphQlResponse first = checkIn(user, place());
        assertThat(ids(first, "$.data.createCheckIn.challengeProgress[*].id")).isNotEmpty();
        GraphQlResponse second = checkIn(user, place("Second " + UUID.randomUUID(), ISTANBUL_LAT + 0.02, ISTANBUL_LNG));
        assertThat(second.value("$.errors")).as(second.body()).isNull();
        assertThat(count("SELECT count(*) FROM user_challenge uc JOIN challenge c ON c.id = uc.challenge_id"
                + " WHERE uc.user_id = ? AND c.template_id = ? AND uc.status = 'COMPLETED'", user.id(), templateId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'CHALLENGE_COMPLETED'"
                + " AND amount = 33", user.id())).isEqualTo(1);
        assertThat(ids(second, "$.data.createCheckIn.completedChallenges[*].id"))
                .contains(instances.<String>path("$.data.adminChallenges.edges[0].node.id"));
        GraphQlResponse after = adminOk("query($t: ID) { adminChallenges(templateId: $t) { edges { node { participants completions } } } }",
                Map.of("t", templateId.toString()));
        assertThat((Integer) after.path("$.data.adminChallenges.edges[0].node.participants")).isEqualTo(1);
        assertThat((Integer) after.path("$.data.adminChallenges.edges[0].node.completions")).isEqualTo(1);
    }

    @Test
    void aOneOffInstanceWithAnExplicitWindowIsAdvancedAndSnapshotsTheTemplate_D082() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = template("TEST_ADM_ONEOFF", "TOTAL_CHECKINS", 1, Map.of());
        input.put("recurrence", "NONE");
        input.put("rewardPoints", 21);
        UUID templateId = createTemplate(input);
        // A template without recurrence has no generated instance.
        assertThat(count("SELECT count(*) FROM challenge WHERE template_id = ?", templateId)).isZero();

        Map<String, Object> instance = new HashMap<>();
        instance.put("templateId", templateId.toString());
        instance.put("startsAt", "2026-01-10T00:00:00Z");
        instance.put("endsAt", "2026-01-20T00:00:00Z");
        instance.put("titleEn", "Mid-January sprint");
        GraphQlResponse created = adminOk(CREATE_INSTANCE, Map.of("input", instance));
        assertThat(created.<String>path("$.data.adminCreateChallenge.periodKey")).isNull();
        assertThat((String) created.path("$.data.adminCreateChallenge.titleEn")).isEqualTo("Mid-January sprint");
        assertThat((String) created.path("$.data.adminCreateChallenge.titleTr")).isEqualTo("TEST_ADM_ONEOFF tr");
        assertThat((Integer) created.path("$.data.adminCreateChallenge.rewardPoints")).isEqualTo(21);
        assertThat(audit("CHALLENGE_CREATE")).isEqualTo(1);

        // The template changes afterwards; the instance keeps what it was created with (BR-9.1).
        adminOk(UPDATE, Map.of("input", Map.of("id", templateId.toString(), "rewardPoints", 99,
                "rule", Map.of("type", "TOTAL_CHECKINS", "target", 4))));
        GraphQlResponse listed = adminOk("query($t: ID) { adminChallenges(templateId: $t) { edges { node { target rewardPoints } } } }",
                Map.of("t", templateId.toString()));
        assertThat((Integer) listed.path("$.data.adminChallenges.edges[0].node.target")).isEqualTo(1);
        assertThat((Integer) listed.path("$.data.adminChallenges.edges[0].node.rewardPoints")).isEqualTo(21);

        GraphQlResponse result = checkIn(user, place());
        assertThat(ids(result, "$.data.createCheckIn.completedChallenges[*].id")).hasSize(1);
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'CHALLENGE_COMPLETED' AND amount = 21",
                user.id())).isEqualTo(1);
    }

    @Test
    void anInstanceOutsideItsWindowIsNotAdvanced_BR9_3() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = template("TEST_ADM_LATER", "TOTAL_CHECKINS", 1, Map.of());
        input.put("recurrence", "NONE");
        UUID templateId = createTemplate(input);
        adminOk(CREATE_INSTANCE, Map.of("input", Map.of("templateId", templateId.toString(), "startsAt", "2026-01-16T00:00:00Z",
                "endsAt", "2026-01-30T00:00:00Z")));
        checkInOk(user, place());
        assertThat(count("SELECT count(*) FROM user_challenge uc JOIN challenge c ON c.id = uc.challenge_id"
                + " WHERE uc.user_id = ? AND c.template_id = ?", user.id(), templateId)).isZero();
        clock.advance(Duration.ofDays(2));
        GraphQlResponse inside = checkIn(user, place("Later " + UUID.randomUUID(), ISTANBUL_LAT + 0.02, ISTANBUL_LNG));
        assertThat(ids(inside, "$.data.createCheckIn.completedChallenges[*].id")).hasSize(1);
    }

    @Test
    void theRewardBadgeOfATemplateIsGrantedOnCompletion_BR9_4() {
        TestUser user = createSignedInUser();
        UUID badge = UUID.fromString(adminOk(AdminBadgesIT.CREATE, Map.of("input", AdminBadgesIT.badge("TEST_ADM_REWARD_BADGE",
                "ACHIEVEMENT", "DISTINCT_CITIES", Map.of("n", 50)))).path("$.data.adminCreateBadge.id"));
        Map<String, Object> input = template("TEST_ADM_WITH_BADGE", "TOTAL_CHECKINS", 1, Map.of());
        input.put("rewardBadgeId", badge.toString());
        UUID templateId = createTemplate(input);

        checkInOk(user, place());
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id = ?", user.id(), badge)).isEqualTo(1);
        assertThat(templateId).isNotNull();
        // Removing the badge from the template.
        GraphQlResponse cleared = adminOk(UPDATE, Map.of("input", Map.of("id", templateId.toString(), "clearRewardBadge", true)));
        assertThat(cleared.<String>path("$.data.adminUpdateChallengeTemplate.rewardBadgeId")).isNull();
    }

    // ---- validation of every BR-9.3 type --------------------------------------------------------------

    @Test
    void everyChallengeRuleTypeIsCreatedWithItsOwnParameters_BR9_3() {
        Map<String, Map<String, Object>> valid = new java.util.LinkedHashMap<>();
        valid.put("CHECKINS_IN_HOURS", Map.of("fromHour", 22, "toHour", 5));
        valid.put("PHOTO_CHECKINS", Map.of());
        valid.put("CONSECUTIVE_DAYS", Map.of());
        valid.put("BADGES_EARNED", Map.of());
        valid.put("WEEKEND_CHECKINS", Map.of());
        valid.put("CATEGORY_DISTINCT_PLACES", Map.of("categories", List.of("MUSEUM", "CAFE")));
        valid.put("NEW_CITIES", Map.of());
        valid.put("TOTAL_CHECKINS", Map.of());
        int n = 0;
        for (Map.Entry<String, Map<String, Object>> entry : valid.entrySet()) {
            Map<String, Object> input = template("TEST_ADM_TYPE_" + n++, entry.getKey(), 3, entry.getValue());
            input.put("active", false);
            GraphQlResponse response = adminOk(CREATE, Map.of("input", input));
            assertThat((String) response.path("$.data.adminCreateChallengeTemplate.ruleType")).isEqualTo(entry.getKey());
        }
        assertThat(count("SELECT count(*) FROM challenge_template WHERE code LIKE 'TEST\\_ADM\\_TYPE\\_%'")).isEqualTo(8);
        assertThat(audit("CHALLENGE_TEMPLATE_CREATE")).isEqualTo(8);
        GraphQlResponse hours = adminOk("{ adminChallengeTemplates { code ruleType fromHour toHour categories } }", Map.of());
        List<Map<String, Object>> rows = hours.path("$.data.adminChallengeTemplates");
        assertThat(rows).anySatisfy(row -> {
            assertThat(row.get("code")).isEqualTo("TEST_ADM_TYPE_0");
            assertThat(row.get("fromHour")).isEqualTo(22);
            assertThat(row.get("toHour")).isEqualTo(5);
        });
        assertThat(rows).hasSizeGreaterThanOrEqualTo(12 + 8);
    }

    @Test
    void aRuleTheEngineCouldNotReadIsRefusedWithTheOffendingField_BR9_3() {
        assertThat(violations(admin(CREATE, Map.of("input", template("TEST_BAD_A", "CHECKINS_IN_HOURS", 3, Map.of())))))
                .containsExactly("rule.fromHour/Invalid");
        assertThat(violations(admin(CREATE, Map.of("input", template("TEST_BAD_B", "CHECKINS_IN_HOURS", 3,
                Map.of("fromHour", 5, "toHour", 5)))))).containsExactly("rule.toHour/Invalid");
        assertThat(violations(admin(CREATE, Map.of("input", template("TEST_BAD_C", "TOTAL_CHECKINS", 3,
                Map.of("categories", List.of("CAFE"))))))).containsExactly("rule.categories/Invalid");
        assertThat(violations(admin(CREATE, Map.of("input", template("TEST_BAD_D", "CATEGORY_DISTINCT_PLACES", 3, Map.of())))))
                .containsExactly("rule.categories/Invalid");
        assertThat(violations(admin(CREATE, Map.of("input", template("TEST_BAD_E", "TOTAL_CHECKINS", 0, Map.of())))))
                .containsExactly("rule.target/Range");
        assertThat(violations(admin(CREATE, Map.of("input", template("TEST_BAD_F", "TOTAL_CHECKINS", 10001, Map.of())))))
                .containsExactly("rule.target/Range");
        assertThat(violations(admin(CREATE, Map.of("input", template("bad code", "TOTAL_CHECKINS", 3, Map.of())))))
                .containsExactly("code/Format");
        Map<String, Object> reward = template("TEST_BAD_G", "TOTAL_CHECKINS", 3, Map.of());
        reward.put("rewardPoints", -5);
        reward.put("rewardBadgeId", UUID.randomUUID().toString());
        assertThat(violations(admin(CREATE, Map.of("input", reward))))
                .containsExactlyInAnyOrder("rewardPoints/Range", "rewardBadgeId/NotAllowed");
        // A monthly winner badge cannot be a reward (BadgeEngine.grantReward refuses it).
        UUID monthly = jdbc.queryForObject("SELECT id FROM badge WHERE badge_group = 'MONTHLY' LIMIT 1", UUID.class);
        Map<String, Object> monthlyReward = template("TEST_BAD_H", "TOTAL_CHECKINS", 3, Map.of());
        monthlyReward.put("rewardBadgeId", monthly.toString());
        assertThat(violations(admin(CREATE, Map.of("input", monthlyReward)))).containsExactly("rewardBadgeId/NotAllowed");
        createTemplate(template("TEST_DUP_T", "TOTAL_CHECKINS", 3, Map.of()));
        assertThat(violations(admin(CREATE, Map.of("input", template("TEST_DUP_T", "TOTAL_CHECKINS", 3, Map.of())))))
                .containsExactly("code/Taken");
        assertThat(count("SELECT count(*) FROM challenge_template WHERE code LIKE 'TEST\\_BAD\\_%'")).isZero();
        assertThat(audit("CHALLENGE_TEMPLATE_CREATE")).isEqualTo(1);
    }

    @Test
    void theWindowOfAOneOffInstanceIsValidated_D082() {
        Map<String, Object> input = template("TEST_ADM_WINDOW", "TOTAL_CHECKINS", 1, Map.of());
        input.put("recurrence", "NONE");
        String templateId = createTemplate(input).toString();
        assertThat(violations(admin(CREATE_INSTANCE, Map.of("input", Map.of("templateId", templateId,
                "startsAt", "2026-02-10T00:00:00Z", "endsAt", "2026-02-01T00:00:00Z"))))).containsExactly("endsAt/Window");
        assertThat(violations(admin(CREATE_INSTANCE, Map.of("input", Map.of("templateId", templateId,
                "startsAt", "2025-12-01T00:00:00Z", "endsAt", "2026-01-01T00:00:00Z"))))).containsExactly("endsAt/Window");
        assertThat(violations(admin(CREATE_INSTANCE, Map.of("input", Map.of("templateId", templateId,
                "startsAt", "2026-02-01T00:00:00Z", "endsAt", "2028-02-01T00:00:00Z"))))).containsExactly("endsAt/Window");
        assertThat(admin(CREATE_INSTANCE, Map.of("input", Map.of("templateId", UUID.randomUUID().toString(),
                "startsAt", "2026-02-01T00:00:00Z", "endsAt", "2026-02-05T00:00:00Z"))).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(count("SELECT count(*) FROM challenge")).isZero();
        assertThat(audit("CHALLENGE_CREATE")).isZero();
    }

    @Test
    void aOneOffWindowOf366DaysIsAcceptedAndOneSecondMoreIsRefused_D082() {
        Map<String, Object> input = template("TEST_ADM_366", "TOTAL_CHECKINS", 1, Map.of());
        input.put("recurrence", "NONE");
        String templateId = createTemplate(input).toString();
        java.time.Instant start = clock.instant();
        assertThat(violations(admin(CREATE_INSTANCE, Map.of("input", Map.of("templateId", templateId, "startsAt", start.toString(),
                "endsAt", start.plus(Duration.ofDays(366)).plusSeconds(1).toString()))))).containsExactly("endsAt/Window");
        GraphQlResponse exact = adminOk(CREATE_INSTANCE, Map.of("input", Map.of("templateId", templateId, "startsAt", start.toString(),
                "endsAt", start.plus(Duration.ofDays(366)).toString())));
        assertThat(exact.<String>path("$.data.adminCreateChallenge.id")).isNotNull();
    }

    @Test
    void aTemplateIsEditedAndSwitchedOffAndOn_ADM3() {
        UUID id = createTemplate(template("TEST_ADM_EDIT", "TOTAL_CHECKINS", 3, Map.of()));
        GraphQlResponse off = adminOk(UPDATE, Map.of("input", Map.of("id", id.toString(), "active", false, "nameEn", "Renamed")));
        assertThat((Boolean) off.path("$.data.adminUpdateChallengeTemplate.active")).isFalse();
        assertThat((String) off.path("$.data.adminUpdateChallengeTemplate.nameEn")).isEqualTo("Renamed");
        assertThat(audit("CHALLENGE_TEMPLATE_UPDATE")).isEqualTo(1);
        String after = jdbc.queryForObject("SELECT after_json::text FROM admin_audit_log WHERE action = 'CHALLENGE_TEMPLATE_UPDATE'",
                String.class);
        assertThat(after).contains("\"active\": false").contains("\"nameEn\": \"Renamed\"").doesNotContain("target");
        assertThat(admin(UPDATE, Map.of("input", Map.of("id", UUID.randomUUID().toString(), "active", true))).errorCode())
                .isEqualTo("NOT_FOUND");
        assertThat(violations(admin(UPDATE, Map.of("input", Map.of("id", id.toString(), "clearRewardBadge", true,
                "rewardBadgeId", UUID.randomUUID().toString()))))).containsExactly("rewardBadgeId/Conflict");
    }
}
