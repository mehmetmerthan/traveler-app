package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import graphql.schema.GraphQLArgument;
import graphql.schema.GraphQLEnumType;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLInputObjectField;
import graphql.schema.GraphQLInputObjectType;
import graphql.schema.GraphQLInputType;
import graphql.schema.GraphQLList;
import graphql.schema.GraphQLNonNull;
import graphql.schema.GraphQLObjectType;
import graphql.schema.GraphQLScalarType;
import graphql.schema.GraphQLSchema;
import graphql.schema.GraphQLTypeUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.GraphQlSource;

/**
 * TESTING section 3 "Admin and hardening", ARCHITECTURE section 6 (P6-02 MINOR-8): every page is bounded. The test reads the
 * live schema and, for each query field with a {@code first} or {@code limit} argument, proves that 0, a negative number and one
 * more than the bound are {@code VALIDATION_FAILED} on that argument and that the bound itself is not. Bounds: 50 everywhere,
 * except the frozen leaderboard archive of the administrator (200). A new paged field is covered by the next run; a paged field
 * below the root (which this test cannot reach) fails the last test until it is handled.
 */
class PageBoundsIT extends AdminTestBase {

    private static final int DEFAULT_BOUND = 50;
    /** The one field whose page may be larger (API_CONTRACT section 10, admin: the archive of a closed month). */
    private static final Map<String, Integer> BOUNDS = Map.of("adminMonthlyLeaderboard", 200);

    @Autowired
    GraphQlSource graphQlSource;

    private record Paged(GraphQLFieldDefinition field, String argument) {

        int bound() {
            return BOUNDS.getOrDefault(field.getName(), DEFAULT_BOUND);
        }
    }

    private List<Paged> pagedRoots() {
        List<Paged> paged = new ArrayList<>();
        for (GraphQLFieldDefinition field : graphQlSource.schema().getQueryType().getFieldDefinitions()) {
            for (GraphQLArgument argument : field.getArguments()) {
                if (argument.getName().equals("first") || argument.getName().equals("limit")) {
                    paged.add(new Paged(field, argument.getName()));
                }
            }
        }
        return paged;
    }

    @Test
    void theSchemaHasManyPagedFieldsIncludingTheAdminOnes() {
        List<String> names = pagedRoots().stream().map(p -> p.field().getName()).toList();

        assertThat(names).contains("homeFeed", "followers", "notifications", "searchUsers", "nearbyPlaces", "searchPlaces",
                "leaderboard", "adminUsers", "adminAuditLog", "adminMonthlyLeaderboard");
        assertThat(names.size()).isGreaterThanOrEqualTo(25);
    }

    @Test
    void everyPagedFieldRejectsZeroNegativeAndOneBeyondTheBound_ARCH6() {
        List<String> failures = new ArrayList<>();
        for (Paged paged : pagedRoots()) {
            String name = paged.field().getName();
            for (int bad : new int[] {0, -1, paged.bound() + 1, Integer.MAX_VALUE}) {
                GraphQlResponse response = admin(documentOf(paged, bad));
                if (!refusesRange(response, paged.argument())) {
                    failures.add(name + "(" + paged.argument() + ": " + bad + ") -> " + response.body());
                }
            }
            GraphQlResponse atBound = admin(documentOf(paged, paged.bound()));
            String code = atBound.value("$.errors") == null ? null : atBound.errorCode();
            if ("VALIDATION_FAILED".equals(code) && refusesRange(atBound, paged.argument())) {
                failures.add(name + "(" + paged.argument() + ": " + paged.bound() + ") is refused: " + atBound.body());
            }
        }
        assertThat(failures).as("paged fields that do not enforce their bound").isEmpty();
    }

    @Test
    void theOnlyNestedPagedFieldIsTheCityPlacesAndItEnforcesItsBound_ARCH6() {
        List<String> nested = new ArrayList<>();
        graphQlSource.schema().getAllTypesAsList().stream().filter(type -> type instanceof GraphQLObjectType)
                .map(type -> (GraphQLObjectType) type)
                .filter(type -> !type.getName().startsWith("__") && !type.getName().equals("Query")
                        && !type.getName().equals("Mutation"))
                .forEach(type -> type.getFieldDefinitions().forEach(field -> field.getArguments().stream()
                        .filter(a -> a.getName().equals("first") || a.getName().equals("limit"))
                        .forEach(a -> nested.add(type.getName() + "." + field.getName()))));
        assertThat(nested).as("a new nested paged field needs its own bound test here").containsExactly("City.places");

        for (int bad : new int[] {0, -1, 51, Integer.MAX_VALUE}) {
            GraphQlResponse response = admin("{ city(code: \"34\") { places(group: LANDMARKS, first: " + bad
                    + ") { __typename } } }");
            assertThat(violations(response)).as("first: " + bad).contains("first/Range");
        }
        GraphQlResponse atBound = admin("{ city(code: \"34\") { places(group: LANDMARKS, first: 50) { __typename } } }");
        assertThat(atBound.value("$.errors")).as(atBound.body()).isNull();
    }

    /** True when the answer is VALIDATION_FAILED naming the page-size argument with the rule Range. */
    @SuppressWarnings("unchecked")
    private static boolean refusesRange(GraphQlResponse response, String argument) {
        if (response.value("$.errors") == null || !"VALIDATION_FAILED".equals(response.errorCode())) {
            return false;
        }
        List<Map<String, String>> fields = (List<Map<String, String>>) response.value("$.errors[0].extensions.fields");
        return fields != null && fields.stream().anyMatch(f -> argument.equals(f.get("field")) && "Range".equals(f.get("rule")));
    }

    private static String documentOf(Paged paged, int value) {
        List<String> arguments = new ArrayList<>();
        for (GraphQLArgument argument : paged.field().getArguments()) {
            if (argument.getName().equals(paged.argument())) {
                arguments.add(argument.getName() + ": " + value);
            } else if (GraphQLTypeUtil.isNonNull(argument.getType()) && !argument.hasSetDefaultValue()) {
                arguments.add(argument.getName() + ": " + literal(argument.getName(), argument.getType()));
            }
        }
        StringBuilder text = new StringBuilder("query { ").append(paged.field().getName()).append('(')
                .append(String.join(", ", arguments)).append(')');
        if (GraphQLTypeUtil.unwrapAll(paged.field().getType()) instanceof GraphQLObjectType) {
            text.append(" { __typename }");
        }
        return text.append(" }").toString();
    }

    /** Harmless literals that pass the checks of the other arguments, so only the page size can be refused. */
    private static String literal(String name, GraphQLInputType type) {
        if (type instanceof GraphQLNonNull nonNull) {
            return literal(name, (GraphQLInputType) nonNull.getWrappedType());
        }
        if (type instanceof GraphQLList list) {
            return "[" + literal(name, (GraphQLInputType) list.getWrappedType()) + "]";
        }
        if (type instanceof GraphQLEnumType enumType) {
            return name.equals("kind") ? "POPULAR" : enumType.getValues().get(0).getName();
        }
        if (type instanceof GraphQLInputObjectType object) {
            List<String> fields = new ArrayList<>();
            for (GraphQLInputObjectField field : object.getFieldDefinitions()) {
                if (GraphQLTypeUtil.isNonNull(field.getType()) && !field.hasSetDefaultValue()) {
                    fields.add(field.getName() + ": " + literal(field.getName(), field.getType()));
                }
            }
            if (object.getName().equals("PositionInput")) {
                return "{latitude: 41.0, longitude: 29.0}";
            }
            return "{" + String.join(", ", fields) + "}";
        }
        if (type instanceof GraphQLScalarType scalar) {
            return switch (scalar.getName()) {
                case "Int" -> "1";
                case "Float" -> "1.0";
                case "Boolean" -> "true";
                case "ID" -> "\"" + UUID.randomUUID() + "\"";
                case "DateTime" -> "\"2026-01-01T00:00:00Z\"";
                default -> name.equals("month") ? "\"2020-01\"" : "\"abcd\"";
            };
        }
        throw new IllegalStateException("No literal for " + type);
    }
}
