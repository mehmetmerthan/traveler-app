package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.support.GraphQlResponse;
import graphql.schema.GraphQLFieldDefinition;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.graphql.execution.GraphQlSource;

/**
 * BR-20.4, DATA_MODEL sections 7 and 9: every admin write writes exactly one audit row in its own transaction, reads write none,
 * the log is append-only, it holds no personal data, it is read newest first, and an account deletion clears the references.
 */
class AdminAuditIT extends AdminTestBase {

    @Autowired
    GraphQlSource graphQlSource;

    /** One write operation: how to run it, and the audit row it must leave. */
    private record Write(String action, String entityType, Supplier<GraphQlResponse> run) {}

    private UUID report;
    private UUID badge;
    private UUID template;
    private UUID comment;
    private UUID checkIn;

    private Map<String, Write> writes() {
        TestUser subject = createSignedInUser();
        jdbc.update("UPDATE user_account SET username = 'zorbaxia_q', email = 'zorbaxia@example.test' WHERE id = ?", subject.id());
        jdbc.update("UPDATE user_profile SET first_name = 'Zorbaxia', last_name = 'Quillfeather' WHERE user_id = ?", subject.id());
        TestUser reporter = createSignedInUser();
        UUID place = place("Audit Place " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG);
        checkIn = checkInOk(subject, place);
        comment = UUID.randomUUID();
        jdbc.update("INSERT INTO comment (id, checkin_id, author_id, body, created_at) VALUES (?, ?, ?, 'fine', now())", comment,
                checkIn, reporter.id());
        jdbc.update("UPDATE checkin SET comment_count = 1 WHERE id = ?", checkIn);
        report = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO report (id, reporter_id, subject_user_id, target_type, target_id, reason, status, created_at)
                VALUES (?, ?, ?, 'USER', ?, 'SPAM', 'OPEN', now())""", report, reporter.id(), subject.id(), subject.id());
        badge = UUID.fromString(adminOk(AdminBadgesIT.CREATE, Map.of("input", AdminBadgesIT.badge("TEST_AUDIT_BASE", "ACHIEVEMENT",
                "DISTINCT_PLACES", Map.of("n", 40)))).path("$.data.adminCreateBadge.id"));
        template = UUID.fromString(adminOk(AdminChallengesIT.CREATE, Map.of("input", Map.of("code", "TEST_AUDIT_TEMPLATE", "recurrence",
                "NONE", "rule", Map.of("type", "TOTAL_CHECKINS", "target", 3), "nameTr", "a", "nameEn", "b")))
                .path("$.data.adminCreateChallengeTemplate.id"));
        jdbc.execute("TRUNCATE admin_audit_log");

        Map<String, Write> writes = new LinkedHashMap<>();
        String id = subject.id().toString();
        writes.put("adminSuspendUser", new Write("USER_SUSPEND", "USER", () -> admin(AdminUsersIT.SUSPEND, Map.of("id", id))));
        writes.put("adminUnsuspendUser", new Write("USER_UNSUSPEND", "USER", () -> admin(AdminUsersIT.UNSUSPEND, Map.of("id", id))));
        writes.put("adminCreateBadge", new Write("BADGE_CREATE", "BADGE", () -> admin(AdminBadgesIT.CREATE,
                Map.of("input", AdminBadgesIT.badge("TEST_AUDIT_NEW", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 41))))));
        writes.put("adminUpdateBadge", new Write("BADGE_UPDATE", "BADGE", () -> admin(AdminBadgesIT.UPDATE,
                Map.of("input", Map.of("id", badge.toString(), "nameEn", "Renamed in audit test")))));
        writes.put("adminCreateChallengeTemplate", new Write("CHALLENGE_TEMPLATE_CREATE", "CHALLENGE_TEMPLATE",
                () -> admin(AdminChallengesIT.CREATE, Map.of("input", Map.of("code", "TEST_AUDIT_TEMPLATE_2", "rule",
                        Map.of("type", "TOTAL_CHECKINS", "target", 3), "nameTr", "a", "nameEn", "b")))));
        writes.put("adminUpdateChallengeTemplate", new Write("CHALLENGE_TEMPLATE_UPDATE", "CHALLENGE_TEMPLATE",
                () -> admin(AdminChallengesIT.UPDATE, Map.of("input", Map.of("id", template.toString(), "nameEn", "changed")))));
        writes.put("adminCreateChallenge", new Write("CHALLENGE_CREATE", "CHALLENGE", () -> admin(AdminChallengesIT.CREATE_INSTANCE,
                Map.of("input", Map.of("templateId", template.toString(), "startsAt", "2026-01-10T00:00:00Z", "endsAt",
                        "2026-01-20T00:00:00Z")))));
        writes.put("adminUpdatePointRule", new Write("POINT_RULE_UPDATE", "POINT_RULE", () -> admin(AdminConfigIT.RULE,
                Map.of("code", "BADGE_SPECIAL", "amount", 120))));
        writes.put("adminUpdateConfig", new Write("CONFIG_UPDATE", "CONFIG", () -> admin(AdminConfigIT.UPDATE,
                Map.of("key", "checkin.maxPhotos", "value", "4"))));
        writes.put("adminUpdatePlace", new Write("PLACE_UPDATE", "PLACE", () -> admin(
                "mutation($i: AdminUpdatePlaceInput!) { adminUpdatePlace(input: $i) { id } }",
                Map.of("i", Map.of("id", place.toString(), "name", "Audit Place Renamed")))));
        writes.put("adminUpdatePlaceCategory", new Write("CATEGORY_UPDATE", "PLACE_CATEGORY", () -> admin(
                "mutation($i: AdminUpdatePlaceCategoryInput!) { adminUpdatePlaceCategory(input: $i) { code } }",
                Map.of("i", Map.of("code", "OTHER", "iconKey", "other")))));
        writes.put("adminResolveReport", new Write("REPORT_RESOLVE", "REPORT", () -> admin(AdminModerationIT.RESOLVE,
                Map.of("i", Map.of("reportId", report.toString(), "status", "DISMISSED", "note", "no problem here")))));
        writes.put("adminRemoveContent", new Write("CONTENT_REMOVE", "COMMENT", () -> admin(AdminModerationIT.REMOVE,
                Map.of("i", Map.of("targetType", "COMMENT", "targetId", comment.toString(), "reason", "SPAM")))));
        return writes;
    }

    @Test
    void everyAdminMutationOfTheSchemaHasAWriteHereAndEachWriteLeavesExactlyOneRow_BR20_4() {
        List<String> inSchema = graphQlSource.schema().getMutationType().getFieldDefinitions().stream()
                .map(GraphQLFieldDefinition::getName).filter(name -> name.startsWith("admin")).toList();
        Map<String, Write> writes = writes();
        assertThat(writes.keySet()).as("a new admin mutation needs a scenario here, so that its audit row is proved")
                .containsExactlyInAnyOrderElementsOf(inSchema);

        for (Map.Entry<String, Write> entry : writes.entrySet()) {
            int before = count("SELECT count(*) FROM admin_audit_log");
            GraphQlResponse response = entry.getValue().run().get();
            assertThat(response.value("$.errors")).as(entry.getKey() + ": " + response.body()).isNull();
            assertThat(count("SELECT count(*) FROM admin_audit_log")).as(entry.getKey()).isEqualTo(before + 1);
            Map<String, Object> row = jdbc.queryForMap("SELECT admin_id, action, entity_type, created_at FROM admin_audit_log"
                    + " WHERE action = ?", entry.getValue().action());
            assertThat(row).as(entry.getKey()).containsEntry("admin_id", admin.id())
                    .containsEntry("entity_type", entry.getValue().entityType());
            clock.advance(Duration.ofMinutes(1));
        }
    }

    @Test
    void noRowHoldsAPersonalNameOrEmailOrFreeTextNote_DATA_MODEL_9() {
        Map<String, Write> writes = writes();
        writes.values().forEach(write -> write.run().get());
        List<String> documents = jdbc.queryForList("SELECT coalesce(before_json::text, '') || coalesce(after_json::text, '')"
                + " || coalesce(entity_key, '') FROM admin_audit_log", String.class);
        assertThat(documents).hasSize(writes.size());
        for (String document : documents) {
            assertThat(document).doesNotContain("zorbaxia").doesNotContain("Zorbaxia").doesNotContain("Quillfeather")
                    .doesNotContain("example.test").doesNotContain("no problem here").doesNotContain("fine");
        }
        // The suspension row is the state change and the id of the user, nothing else.
        assertThat(jdbc.queryForObject("SELECT after_json::text FROM admin_audit_log WHERE action = 'USER_SUSPEND'", String.class))
                .isEqualTo("{\"suspended\": true}");
        assertThat(jdbc.queryForObject("SELECT before_json::text FROM admin_audit_log WHERE action = 'USER_SUSPEND'", String.class))
                .isEqualTo("{\"suspended\": false}");
    }

    @Test
    void readsWriteNothing_BR20_4() {
        TestUser user = createSignedInUser();
        List<GraphQLFieldDefinition> queries = graphQlSource.schema().getQueryType().getFieldDefinitions().stream()
                .filter(field -> field.getName().startsWith("admin")).toList();
        assertThat(queries.size()).isGreaterThanOrEqualTo(14);
        for (GraphQLFieldDefinition query : queries) {
            GraphQlResponse response = graphql(documentOf("query", query), Map.of(), token(admin));
            assertThat(response.errorCodeOrNull()).as(query.getName() + ": " + response.body())
                    .isNotIn("UNAUTHENTICATED", "FORBIDDEN", "INTERNAL_ERROR");
        }
        assertThat(count("SELECT count(*) FROM admin_audit_log")).isZero();
        assertThat(user).isNotNull();
    }

    // ---- append-only -----------------------------------------------------------------------------------

    @Test
    void theLogIsAppendOnlyAtTheDatabase_BR20_4() {
        adminOk(AdminConfigIT.UPDATE, Map.of("key", "checkin.maxPhotos", "value", "4"));
        assertThat(count("SELECT count(*) FROM admin_audit_log")).isEqualTo(1);

        assertThatThrownBy(() -> jdbc.update("DELETE FROM admin_audit_log")).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("UPDATE admin_audit_log SET action = 'OTHER'")).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("UPDATE admin_audit_log SET after_json = '{}'::jsonb"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("UPDATE admin_audit_log SET created_at = now()")).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("UPDATE admin_audit_log SET admin_id = ?", UUID.randomUUID()))
                .isInstanceOf(DataAccessException.class);
        assertThat(count("SELECT count(*) FROM admin_audit_log WHERE action = 'CONFIG_UPDATE'")).isEqualTo(1);
        // The two references can be cleared, which is what an account deletion does.
        assertThat(jdbc.update("UPDATE admin_audit_log SET admin_id = NULL, entity_id = NULL")).isEqualTo(1);
    }

    @Test
    void aFailingAuditInsertRollsTheWriteBack_BR20_4() {
        TestUser victim = createSignedInUser();
        jdbc.execute("""
                CREATE FUNCTION audit_test_fail() RETURNS trigger AS $$
                BEGIN RAISE EXCEPTION 'audit insert refused for the test'; END; $$ LANGUAGE plpgsql""");
        jdbc.execute("CREATE TRIGGER audit_test_fail_trigger BEFORE INSERT ON admin_audit_log FOR EACH ROW"
                + " EXECUTE FUNCTION audit_test_fail()");
        try {
            GraphQlResponse response = admin(AdminUsersIT.SUSPEND, Map.of("id", victim.id().toString()));
            assertThat(response.errorCode()).isEqualTo("INTERNAL_ERROR");
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ? AND suspended_at IS NOT NULL", victim.id())).isZero();
            assertThat(count("SELECT count(*) FROM user_session WHERE user_id = ? AND revoked_at IS NOT NULL", victim.id())).isZero();
        } finally {
            jdbc.execute("DROP TRIGGER audit_test_fail_trigger ON admin_audit_log");
            jdbc.execute("DROP FUNCTION audit_test_fail()");
        }
        GraphQlResponse response = admin(AdminUsersIT.SUSPEND, Map.of("id", victim.id().toString()));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    // ---- account deletion ---------------------------------------------------------------------------------

    @Test
    void deletingAnAccountClearsTheReferencesAndKeepsTheRows_DATA_MODEL_9() {
        Real user = real("audit_subject");
        adminOk(AdminUsersIT.SUSPEND, Map.of("id", user.user().id().toString()));
        adminOk(AdminUsersIT.UNSUSPEND, Map.of("id", user.user().id().toString()));
        adminOk(AdminConfigIT.UPDATE, Map.of("key", "checkin.maxPhotos", "value", "4"));
        assertThat(count("SELECT count(*) FROM admin_audit_log WHERE entity_id = ?", user.user().id())).isEqualTo(2);

        GraphQlResponse login = graphql("mutation($i: LoginInput!) { login(input: $i) { accessToken } }",
                Map.of("i", Map.of("login", user.username(), "password", PASSWORD, "device", Map.of("platform", "IOS"))));
        String token = login.path("$.data.login.accessToken");
        GraphQlResponse deleted = graphql("mutation($i: DeleteAccountInput!) { deleteAccount(input: $i) { success } }",
                Map.of("i", Map.of("password", PASSWORD)), token);
        assertThat(deleted.value("$.errors")).as(deleted.body()).isNull();

        assertThat(count("SELECT count(*) FROM admin_audit_log")).as("the rows stay").isEqualTo(3);
        assertThat(count("SELECT count(*) FROM admin_audit_log WHERE entity_type = 'USER' AND entity_id IS NULL")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM admin_audit_log WHERE admin_id = ?", admin.id())).isEqualTo(3);

        // The administrator's own account goes: the rows stay with the reference cleared.
        jdbc.update("DELETE FROM user_account WHERE id = ?", admin.id());
        assertThat(count("SELECT count(*) FROM admin_audit_log")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM admin_audit_log WHERE admin_id IS NULL")).isEqualTo(3);
    }

    // ---- reading the log ------------------------------------------------------------------------------------

    @Test
    void theLogIsReadNewestFirstWithFiltersAndPaging_BR20_4() {
        TestUser second = createSignedInUser("ADMIN");
        adminOk(AdminConfigIT.UPDATE, Map.of("key", "checkin.maxPhotos", "value", "4"));
        clock.advance(Duration.ofMinutes(1));
        adminOk(AdminConfigIT.RULE, Map.of("code", "BADGE_SPECIAL", "amount", 120));
        clock.advance(Duration.ofMinutes(1));
        GraphQlResponse byOther = graphql(AdminConfigIT.UPDATE, Map.of("key", "checkin.maxPhotos", "value", "3"), token(second));
        assertThat(byOther.value("$.errors")).as(byOther.body()).isNull();

        String query = """
                query($t: String, $a: String, $adm: ID, $first: Int, $after: String) {
                  adminAuditLog(entityType: $t, action: $a, adminId: $adm, first: $first, after: $after) {
                    edges { node { id adminId adminUsername action entityType entityId entityKey before after createdAt } }
                    pageInfo { hasNextPage endCursor } } }""";
        GraphQlResponse all = adminOk(query, new HashMap<>());
        assertThat(all.<List<String>>path("$.data.adminAuditLog.edges[*].node.action"))
                .containsExactly("CONFIG_UPDATE", "POINT_RULE_UPDATE", "CONFIG_UPDATE");
        assertThat(all.<String>path("$.data.adminAuditLog.edges[0].node.adminId")).isEqualTo(second.id().toString());
        assertThat(all.<String>path("$.data.adminAuditLog.edges[0].node.entityKey")).isEqualTo("checkin.maxPhotos");
        assertThat(all.<String>path("$.data.adminAuditLog.edges[0].node.before")).contains("\"value\": \"4\"");
        assertThat(all.<String>path("$.data.adminAuditLog.edges[0].node.after")).contains("\"value\": \"3\"");
        assertThat(all.<String>path("$.data.adminAuditLog.edges[2].node.before")).contains("\"value\": \"5\"");

        Map<String, Object> byType = new HashMap<>();
        byType.put("t", "POINT_RULE");
        assertThat(adminOk(query, byType).<List<String>>path("$.data.adminAuditLog.edges[*].node.action"))
                .containsExactly("POINT_RULE_UPDATE");
        Map<String, Object> byAction = new HashMap<>();
        byAction.put("a", "CONFIG_UPDATE");
        assertThat(adminOk(query, byAction).<List<String>>path("$.data.adminAuditLog.edges")).hasSize(2);
        Map<String, Object> byAdmin = new HashMap<>();
        byAdmin.put("adm", admin.id().toString());
        assertThat(adminOk(query, byAdmin).<List<String>>path("$.data.adminAuditLog.edges[*].node.action"))
                .containsExactly("POINT_RULE_UPDATE", "CONFIG_UPDATE");

        Map<String, Object> paged = new HashMap<>();
        paged.put("first", 2);
        GraphQlResponse page = adminOk(query, paged);
        assertThat((Boolean) page.path("$.data.adminAuditLog.pageInfo.hasNextPage")).isTrue();
        paged.put("after", page.path("$.data.adminAuditLog.pageInfo.endCursor"));
        GraphQlResponse next = adminOk(query, paged);
        assertThat(next.<List<String>>path("$.data.adminAuditLog.edges[*].node.action")).containsExactly("CONFIG_UPDATE");
        assertThat((Boolean) next.path("$.data.adminAuditLog.pageInfo.hasNextPage")).isFalse();
        Map<String, Object> bad = new HashMap<>();
        bad.put("adm", "nope");
        assertThat(admin(query, bad).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(new ArrayList<>(all.<List<String>>path("$.data.adminAuditLog.edges[*].node.adminUsername"))).hasSize(3);
    }
}
