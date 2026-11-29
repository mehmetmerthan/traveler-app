package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLSchema;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.GraphQlSource;

/**
 * BR-20.3, API_CONTRACT section 3: every root field named {@code admin...} requires the role ADMIN, enforced centrally before the
 * resolver runs. The test enumerates the fields from the runtime schema (no list is kept by hand) and proves three cases for each:
 * anonymous is UNAUTHENTICATED, an authenticated non-admin is FORBIDDEN, an administrator is not refused. A new admin field that
 * is added to the schema is covered by the next run without a change here.
 */
class AdminAuthorizationIT extends AdminTestBase {

    @Autowired
    GraphQlSource graphQlSource;

    private record Root(String kind, GraphQLFieldDefinition field) {

        String name() {
            return field.getName();
        }
    }

    private List<Root> adminRoots() {
        GraphQLSchema schema = graphQlSource.schema();
        List<Root> roots = new ArrayList<>();
        schema.getQueryType().getFieldDefinitions().stream().filter(f -> f.getName().startsWith("admin"))
                .forEach(f -> roots.add(new Root("query", f)));
        schema.getMutationType().getFieldDefinitions().stream().filter(f -> f.getName().startsWith("admin"))
                .forEach(f -> roots.add(new Root("mutation", f)));
        return roots;
    }

    @Test
    void theSchemaHasAdminOperationsOfEveryArea_ADM() {
        assertThat(adminRoots().stream().map(Root::name)).contains("adminUsers", "adminSuspendUser", "adminCreateBadge",
                "adminCreateChallengeTemplate", "adminUpdatePointRule", "adminUpdateConfig", "adminUpdatePlace",
                "adminReports", "adminRemoveContent", "adminMonthlyLeaderboard", "adminUsageStats", "adminFeedback",
                "adminAuditLog");
        assertThat(adminRoots().size()).isGreaterThanOrEqualTo(28);
    }

    @Test
    void everyAdminRootRejectsAnonymousAndNonAdminsAndAdmitsAnAdministrator_BR20_3() {
        TestUser user = createSignedInUser();
        List<String> failures = new ArrayList<>();
        for (Root root : adminRoots()) {
            String document = documentOf(root.kind(), root.field());
            GraphQlResponse anonymous = graphql(document);
            if (!"UNAUTHENTICATED".equals(anonymous.errorCodeOrNull())) {
                failures.add(root.name() + " anonymous: " + anonymous.body());
            }
            GraphQlResponse forbidden = graphql(document, Map.of(), token(user));
            if (!"FORBIDDEN".equals(forbidden.errorCodeOrNull())) {
                failures.add(root.name() + " user: " + forbidden.body());
            }
            GraphQlResponse allowed = graphql(document, Map.of(), token(admin));
            String code = allowed.errorCodeOrNull();
            if ("UNAUTHENTICATED".equals(code) || "FORBIDDEN".equals(code) || "INTERNAL_ERROR".equals(code)) {
                failures.add(root.name() + " admin: " + allowed.body());
            }
        }
        assertThat(failures).isEmpty();
    }

    @Test
    void theRoleIsTheAccountsRoleNotTheTokenClaim_D047() {
        TestUser plain = createSignedInUser();
        // A token that claims ADMIN for an account that is not one.
        String claimsAdmin = signedToken(TEST_TOKEN_SECRET, "gezgin", plain.id(), plain.sessionId(), "ADMIN",
                clock.instant().plus(Duration.ofMinutes(15)));
        assertThat(graphql("{ adminBadges { id } }", claimsAdmin).errorCode()).isEqualTo("FORBIDDEN");
        // A token that claims USER for an administrator account.
        String claimsUser = signedToken(TEST_TOKEN_SECRET, "gezgin", admin.id(), admin.sessionId(), "USER",
                clock.instant().plus(Duration.ofMinutes(15)));
        assertThat(graphql("{ adminPointRules { code } }", claimsUser).errorCodeOrNull()).isNull();
    }

    @Test
    void aDemotedSuspendedOrSignedOutAdministratorLosesAccessAtOnce_D047() {
        String token = token(admin);
        assertThat(graphql("{ adminPointRules { code } }", token).errorCodeOrNull()).isNull();

        jdbc.update("UPDATE user_account SET role = 'USER' WHERE id = ?", admin.id());
        assertThat(graphql("{ adminPointRules { code } }", token).errorCode()).isEqualTo("FORBIDDEN");

        jdbc.update("UPDATE user_account SET role = 'ADMIN', suspended_at = now() WHERE id = ?", admin.id());
        assertThat(graphql("{ adminPointRules { code } }", token).errorCode()).isEqualTo("UNAUTHENTICATED");

        jdbc.update("UPDATE user_account SET suspended_at = NULL WHERE id = ?", admin.id());
        assertThat(graphql("{ adminPointRules { code } }", token).errorCodeOrNull()).isNull();

        jdbc.update("UPDATE user_session SET revoked_at = now() WHERE user_id = ?", admin.id());
        assertThat(graphql("{ adminPointRules { code } }", token).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    /** The tables an admin write could touch, as one digest each; a refused call must leave every one as it was. */
    private static final List<String> TABLES = List.of("badge", "earned_badge", "challenge_template", "challenge", "point_rule",
            "app_config", "place", "place_category", "report", "user_account", "user_session", "checkin", "comment", "admin_audit_log");

    private Map<String, String> fingerprint() {
        Map<String, String> digests = new java.util.LinkedHashMap<>();
        for (String table : TABLES) {
            digests.put(table, jdbc.queryForObject("SELECT count(*) || ':' || coalesce(md5(string_agg(t::text, ',' ORDER BY t::text)), '')"
                    + " FROM " + table + " t", String.class));
        }
        return digests;
    }

    @Test
    void everyRefusedAdminMutationLeavesNoAuditRowAndChangesNothing_BR20_4() {
        TestUser user = createSignedInUser();
        UUID place = place();
        checkInOk(user, place);
        Map<String, String> before = fingerprint();
        int mutations = 0;
        for (Root root : adminRoots()) {
            if (!root.kind().equals("mutation")) {
                continue;
            }
            mutations++;
            String document = documentOf(root.kind(), root.field());
            assertThat(graphql(document).errorCode()).as(root.name() + " anonymous").isEqualTo("UNAUTHENTICATED");
            assertThat(graphql(document, Map.of(), token(user)).errorCode()).as(root.name() + " user").isEqualTo("FORBIDDEN");
        }
        assertThat(mutations).isGreaterThanOrEqualTo(13);
        assertThat(fingerprint()).isEqualTo(before);
        assertThat(count("SELECT count(*) FROM admin_audit_log")).isZero();
    }

    @Test
    void aRefusedAdminCallStopsBeforeTheResolverEvenWithAnInputItWouldHaveRejected_BR20_3() {
        TestUser user = createSignedInUser();
        // The role is decided before the resolver (and its argument binding) runs: a user cannot probe the shape of an admin input.
        GraphQlResponse response = graphql("mutation { adminUpdateConfig(input: { key: \"x\" }) { key } }", Map.of(),
                token(user));
        assertThat(response.errorCode()).isEqualTo("FORBIDDEN");
        GraphQlResponse anonymous = graphql("mutation { adminUpdateConfig(input: { key: \"x\" }) { key } }");
        assertThat(anonymous.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

}
