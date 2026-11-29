package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.SettingKey;
import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-2, ADM-4, ADM-9, D-036: configuration and point rules edited through the admin API, effective without a restart. */
class AdminConfigIT extends AdminTestBase {

    static final String CONFIG = "{ adminConfig { key type defaultValue value overridden minimum maximum } }";
    static final String UPDATE = """
            mutation($key: String!, $value: String) { adminUpdateConfig(input: {key: $key, value: $value}) {
                key type defaultValue value overridden minimum maximum } }""";
    static final String RULE = "mutation($code: PointReason!, $amount: Int!) {"
            + " adminUpdatePointRule(input: {code: $code, amount: $amount}) { code amount } }";

    private GraphQlResponse set(String key, String value) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("key", key);
        variables.put("value", value);
        return admin(UPDATE, variables);
    }

    private GraphQlResponse setOk(String key, String value) {
        GraphQlResponse response = set(key, value);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response;
    }

    // ---- listing ------------------------------------------------------------------------------------

    @Test
    void everyRegisteredKeyIsListedWithItsTypeDefaultValueAndBounds_BR2() {
        GraphQlResponse response = adminOk(CONFIG, Map.of());
        List<Map<String, Object>> rows = response.path("$.data.adminConfig");
        assertThat(rows.stream().map(row -> row.get("key")).toList())
                .containsExactlyElementsOf(Settings.all().stream().map(SettingKey::name).toList());
        for (Map<String, Object> row : rows) {
            SettingKey<?> key = Settings.all().stream().filter(k -> k.name().equals(row.get("key"))).findFirst().orElseThrow();
            assertThat(row).containsEntry("type", "INTEGER").containsEntry("overridden", false)
                    .containsEntry("defaultValue", String.valueOf(key.defaultValue()))
                    .containsEntry("value", String.valueOf(key.defaultValue()))
                    .containsEntry("minimum", key.minimum()).containsEntry("maximum", key.maximum());
            // The default lies inside the bounds, so "reset" is always a valid value.
            int value = Integer.parseInt((String) row.get("defaultValue"));
            assertThat(value).isBetween(key.minimum(), key.maximum());
        }
        assertThat(rows.stream().map(row -> (String) row.get("key")).toList())
                .contains("explore.previewSize", "report.maxPerHour", "leaderboard.pageSize");
    }

    // ---- validation ------------------------------------------------------------------------------------

    @Test
    void unknownKeysMalformedValuesAndOutOfRangeValuesAreRejectedAndNothingChanges_BR2() {
        assertThat(violations(set("no.such.key", "1"))).containsExactly("key/Unknown");
        assertThat(violations(set("explore.previewSize", "abc"))).containsExactly("value/Format");
        assertThat(violations(set("explore.previewSize", "2.5"))).containsExactly("value/Format");
        assertThat(violations(set("explore.previewSize", ""))).containsExactly("value/Format");
        assertThat(violations(set("explore.previewSize", "11"))).containsExactly("value/Range");
        assertThat(violations(set("explore.previewSize", "0"))).containsExactly("value/Range");
        assertThat(violations(set("leaderboard.pageSize", "51"))).containsExactly("value/Range");
        assertThat(violations(set("checkin.maxPhotos", "11"))).containsExactly("value/Range");
        assertThat(violations(set("auth.accessTokenMinutes", "-1"))).containsExactly("value/Range");
        assertThat(violations(set("report.maxPerHour", "99999999999"))).containsExactly("value/Format");
        assertThat(count("SELECT count(*) FROM app_config")).isZero();
        assertThat(count("SELECT count(*) FROM admin_audit_log")).as("a refused write leaves no row").isZero();
    }

    // ---- effect without a restart ----------------------------------------------------------------------

    @Test
    void theExplorePreviewSizeTakesEffectOnTheNextRequest_D036() {
        TestUser viewer = createSignedInUser();
        String query = "{ exploreSections { kind places { place { name } } } }";
        assertThat(graphql(query, Map.of(), token(viewer)).<List<String>>path("$.data.exploreSections[1].places[*].place.name"))
                .hasSize(10);

        GraphQlResponse changed = setOk("explore.previewSize", "3");
        assertThat((String) changed.path("$.data.adminUpdateConfig.value")).isEqualTo("3");
        assertThat((Boolean) changed.path("$.data.adminUpdateConfig.overridden")).isTrue();
        GraphQlResponse after = graphql(query, Map.of(), token(viewer));
        assertThat(after.<List<String>>path("$.data.exploreSections[*].kind")).contains("BADGE_PLACES");
        assertThat(after.<List<String>>path("$.data.exploreSections[1].places[*].place.name")).hasSize(3);

        // A null value removes the override and the default applies again.
        GraphQlResponse reset = setOk("explore.previewSize", null);
        assertThat((String) reset.path("$.data.adminUpdateConfig.value")).isEqualTo("10");
        assertThat((Boolean) reset.path("$.data.adminUpdateConfig.overridden")).isFalse();
        assertThat(graphql(query, Map.of(), token(viewer)).<List<String>>path("$.data.exploreSections[1].places[*].place.name"))
                .hasSize(10);
    }

    @Test
    void theReportLimitTakesEffectOnTheNextRequest_D036() {
        TestUser reporter = createSignedInUser();
        List<TestUser> targets = List.of(createSignedInUser(), createSignedInUser(), createSignedInUser());
        String mutation = "mutation($t: ID!) { reportContent(input: {targetType: USER, targetId: $t, reason: SPAM}) { reportId } }";
        setOk("report.maxPerHour", "1");
        assertThat(as(reporter, mutation, Map.of("t", targets.get(0).id().toString())).value("$.errors")).isNull();
        assertThat(as(reporter, mutation, Map.of("t", targets.get(1).id().toString())).errorCode()).isEqualTo("RATE_LIMITED");
        setOk("report.maxPerHour", "5");
        assertThat(as(reporter, mutation, Map.of("t", targets.get(1).id().toString())).value("$.errors")).isNull();
        assertThat(as(reporter, mutation, Map.of("t", targets.get(2).id().toString())).value("$.errors")).isNull();
    }

    @Test
    void theLeaderboardPageSizeTakesEffectOnTheNextRequest_D036() {
        List<TestUser> users = List.of(createSignedInUser(), createSignedInUser(), createSignedInUser());
        for (int i = 0; i < users.size(); i++) {
            jdbc.update("UPDATE user_stats SET total_points = ?, points_last_changed_at = now() WHERE user_id = ?", 100 + i,
                    users.get(i).id());
        }
        String query = "{ leaderboard(audience: GLOBAL, period: ALL_TIME) { edges { node { rank } } } }";
        TestUser viewer = users.get(0);
        assertThat(graphql(query, Map.of(), token(viewer)).<List<Integer>>path("$.data.leaderboard.edges[*].node.rank")).hasSize(3);
        setOk("leaderboard.pageSize", "2");
        assertThat(graphql(query, Map.of(), token(viewer)).<List<Integer>>path("$.data.leaderboard.edges[*].node.rank")).hasSize(2);
        setOk("leaderboard.pageSize", "50");
        assertThat(graphql(query, Map.of(), token(viewer)).<List<Integer>>path("$.data.leaderboard.edges[*].node.rank")).hasSize(3);
    }

    @Test
    void aChangeRecordsTheAdministratorAndTheAuditRowHoldsTheKeyAndTheValues_BR20_4() {
        setOk("checkin.maxPerHour", "25");
        clock.advance(java.time.Duration.ofMinutes(1));
        setOk("checkin.maxPerHour", "30");
        assertThat(jdbc.queryForObject("SELECT updated_by FROM app_config WHERE key = 'checkin.maxPerHour'", UUID.class))
                .isEqualTo(admin.id());
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT admin_id, entity_type, entity_id, entity_key, before_json::text AS b, after_json::text AS a
                  FROM admin_audit_log WHERE action = 'CONFIG_UPDATE' ORDER BY created_at, id""");
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("admin_id", admin.id()).containsEntry("entity_type", "CONFIG")
                .containsEntry("entity_key", "checkin.maxPerHour");
        assertThat(rows.get(0).get("entity_id")).isNull();
        assertThat((String) rows.get(1).get("b")).contains("\"value\": \"25\"");
        assertThat((String) rows.get(1).get("a")).contains("\"value\": \"30\"");
    }

    // ---- point rules --------------------------------------------------------------------------------------

    @Test
    void theAmountOfAPointRuleChangesTheNextAwardsOnlyAndNeverTheLedger_BR4_1() {
        TestUser early = createSignedInUser();
        TestUser late = createSignedInUser();
        assertThat(adminOk("{ adminPointRules { code amount } }", Map.of()).<List<String>>path("$.data.adminPointRules[*].code"))
                .containsExactlyInAnyOrder("CHECKIN_BASE", "CHECKIN_WITH_PHOTO", "FIRST_VISIT_PLACE", "FIRST_VISIT_CITY",
                        "FIRST_VISIT_COUNTRY", "BADGE_STANDARD", "BADGE_SPECIAL");
        checkInOk(early, place());

        GraphQlResponse changed = adminOk(RULE, Map.of("code", "CHECKIN_BASE", "amount", 25));
        assertThat((Integer) changed.path("$.data.adminUpdatePointRule.amount")).isEqualTo(25);
        checkInOk(late, place());

        assertThat(count("SELECT amount FROM point_transaction WHERE user_id = ? AND reason = 'CHECKIN_BASE'", early.id()))
                .as("the ledger is never rewritten").isEqualTo(10);
        assertThat(count("SELECT amount FROM point_transaction WHERE user_id = ? AND reason = 'CHECKIN_BASE'", late.id()))
                .isEqualTo(25);
        assertThat(audit("POINT_RULE_UPDATE")).isEqualTo(1);
        String before = jdbc.queryForObject("SELECT before_json::text FROM admin_audit_log WHERE action = 'POINT_RULE_UPDATE'", String.class);
        assertThat(before).isEqualTo("{\"amount\": 10}");
        assertThat(jdbc.queryForObject("SELECT entity_key FROM admin_audit_log WHERE action = 'POINT_RULE_UPDATE'", String.class))
                .isEqualTo("CHECKIN_BASE");
    }

    @Test
    void aPointRuleAmountIsBoundedAndOnlyRulesWithAFixedAmountCanBeChanged_BR4_1() {
        assertThat(violations(admin(RULE, Map.of("code", "CHECKIN_BASE", "amount", -1)))).containsExactly("amount/Range");
        assertThat(violations(admin(RULE, Map.of("code", "CHECKIN_BASE", "amount", 100001)))).containsExactly("amount/Range");
        assertThat(violations(admin(RULE, Map.of("code", "CHALLENGE_COMPLETED", "amount", 5)))).containsExactly("code/NotAllowed");
        assertThat(violations(admin(RULE, Map.of("code", "REVERSAL", "amount", 5)))).containsExactly("code/NotAllowed");
        assertThat(count("SELECT amount FROM point_rule WHERE code = 'CHECKIN_BASE'")).isEqualTo(10);
        assertThat(audit("POINT_RULE_UPDATE")).isZero();
        // Zero is a valid amount: the rule then awards nothing.
        adminOk(RULE, Map.of("code", "CHECKIN_WITH_PHOTO", "amount", 0));
        assertThat(count("SELECT amount FROM point_rule WHERE code = 'CHECKIN_WITH_PHOTO'")).isZero();
    }
}
