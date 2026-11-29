package com.gezgin.common.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.config.GezginProperties;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLObjectType;
import graphql.schema.GraphQLSchema;
import graphql.schema.GraphQLTypeUtil;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.GraphQlSource;

/**
 * ARCHITECTURE section 6, TESTING section 3 "Admin and hardening" (P6-02 MINOR-8): the depth (15), complexity (500) and
 * root-field (10) limits are pinned against the real schema and the real root fields, not only the test-only {@code tree}
 * probe of {@code ErrorMappingIT}.
 */
class RealSchemaLimitsIT extends IntegrationTestBase {

    @Autowired
    GezginProperties properties;

    @Autowired
    GraphQlSource graphQlSource;

    @Test
    void theConfiguredLimitsAreTheDocumentedOnes() {
        assertThat(properties.graphql().maxDepth()).isEqualTo(15);
        assertThat(properties.graphql().maxComplexity()).isEqualTo(500);
        assertThat(properties.graphql().maxRootFields()).isEqualTo(10);
    }

    @Test
    void tenRootFieldsAreServedAndTheEleventhIsRejectedOnTheRealSchema() {
        assertThat(graphql(rootFields(10)).value("$.errors")).isNull();

        GraphQlResponse response = graphql(rootFields(11));

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>path("$.errors[0].message")).containsIgnoringCase("root fields");
        assertThat(response.value("$.data")).isNull();
    }

    @Test
    void aFragmentCannotSmuggleMoreRootFieldsThanTheLimit() {
        StringBuilder spread = new StringBuilder("query { ...A } fragment A on Query {");
        for (int i = 0; i < 11; i++) {
            spread.append(" f").append(i).append(": ping");
        }

        GraphQlResponse response = graphql(spread.append(" }").toString());

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>path("$.errors[0].message")).containsIgnoringCase("root fields");
    }

    @Test
    void complexityFiveHundredIsServedAndFiveHundredAndOneIsRejectedOnTheRealSchema() {
        // One root field and N aliased scalar leaves: complexity N + 1 (every field counts one).
        assertThat(graphql(appInfoWithLeaves(499)).value("$.errors")).isNull();

        GraphQlResponse response = graphql(appInfoWithLeaves(500));

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>path("$.errors[0].message")).containsIgnoringCase("complexity");
    }

    /**
     * The real schema has no type cycle, so no document can be nested deeper than its longest chain of fields. The limit
     * must lie above that chain (or every legitimate client query would be at risk of rejection), and the chain itself is
     * pinned so that adding a cycle or a deeper nesting forces a conscious look at the depth limit.
     */
    @Test
    void theDeepestPossibleQueryOfTheRealSchemaIsWithinTheDepthLimit() {
        GraphQLSchema schema = graphQlSource.schema();
        Map<String, Integer> memo = new HashMap<>();
        int deepest = 0;
        for (GraphQLFieldDefinition root : schema.getQueryType().getFieldDefinitions()) {
            deepest = Math.max(deepest, 1 + depthBelow(root, memo, new HashSet<>()));
        }
        for (GraphQLFieldDefinition root : schema.getMutationType().getFieldDefinitions()) {
            deepest = Math.max(deepest, 1 + depthBelow(root, memo, new HashSet<>()));
        }

        assertThat(deepest).as("the longest chain of nested fields of the real schema").isLessThanOrEqualTo(
                properties.graphql().maxDepth());
        assertThat(deepest).as("a deeper schema or a type cycle needs a new look at gezgin.graphql.max-depth")
                .isBetween(3, 12);
    }

    @Test
    void anOverDeepDocumentIsRejectedByTheConfiguredLimitOnARealRoot() {
        // Introspection types are the one recursive part of the real schema (__Type.ofType). Introspection is off in this
        // profile, but the depth limit is checked first, so the boundary is visible in the message: __type, fields, type and
        // the ofType chain plus the leaf make depth 4 + n.
        assertThat(introspectionOfDepth(15).errors()).as("depth 15 passes the depth limit").doesNotContain("depth");
        GraphQlResponse over = graphql(introspectionOfDepth(16).query());

        assertThat(over.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(over.<String>path("$.errors[0].message")).containsIgnoringCase("depth");
    }

    private record Probe(String query, String errors) {}

    private Probe introspectionOfDepth(int depth) {
        int chain = depth - 4;
        StringBuilder query = new StringBuilder("{ __type(name: \"Query\") { fields { type ");
        for (int i = 0; i < chain; i++) {
            query.append("{ ofType ");
        }
        query.append("{ name }").append(" }".repeat(chain)).append(" } } }");
        GraphQlResponse response = graphql(query.toString());
        return new Probe(query.toString(), response.body());
    }

    private static int depthBelow(GraphQLFieldDefinition field, Map<String, Integer> memo, Set<String> path) {
        if (!(GraphQLTypeUtil.unwrapAll(field.getType()) instanceof GraphQLObjectType type)
                || type.getName().startsWith("Probe")) {
            return 0;
        }
        Integer known = memo.get(type.getName());
        if (known != null) {
            return known;
        }
        if (!path.add(type.getName())) {
            throw new AssertionError("type cycle through " + type.getName() + ": the depth limit needs a new look");
        }
        int deepest = 0;
        for (GraphQLFieldDefinition child : type.getFieldDefinitions()) {
            deepest = Math.max(deepest, 1 + depthBelow(child, memo, path));
        }
        path.remove(type.getName());
        memo.put(type.getName(), deepest);
        return deepest;
    }

    private static String rootFields(int count) {
        StringBuilder query = new StringBuilder("{");
        for (int i = 0; i < count; i++) {
            query.append(" r").append(i).append(": ping");
        }
        return query.append(" }").toString();
    }

    private static String appInfoWithLeaves(int leaves) {
        StringBuilder query = new StringBuilder("{ appInfo {");
        for (int i = 0; i < leaves; i++) {
            query.append(" a").append(i).append(": serverVersion");
        }
        return query.append(" } }").toString();
    }
}
