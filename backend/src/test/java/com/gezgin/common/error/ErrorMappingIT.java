package com.gezgin.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** API_CONTRACT section 5 and section 11: central error mapping, hardening limits, correlation ids. */
class ErrorMappingIT extends IntegrationTestBase {

    @Test
    void typedExceptionYieldsItsCode() {
        GraphQlResponse response = graphql("{ typedError }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("NOT_FOUND");
        assertThat(response.<List<Object>>path("$.errors[0].path")).containsExactly("typedError");
    }

    @Test
    void typedExceptionCarriesStructuredDetails() {
        GraphQlResponse response = graphql("{ rateLimited }");

        assertThat(response.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(response.<Integer>path("$.errors[0].extensions.retryAfterSeconds")).isEqualTo(30);
    }

    @Test
    void notImplementedHasItsOwnCode() {
        assertThat(graphql("{ notImplemented }").errorCode()).isEqualTo("NOT_IMPLEMENTED");
    }

    @Test
    void unknownErrorBecomesInternalErrorWithoutAnyInternalDetail() {
        GraphQlResponse response = graphql("{ explode }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("INTERNAL_ERROR");
        assertThat(response.<String>path("$.errors[0].extensions.correlationId"))
                .isNotBlank()
                .isEqualTo(response.header("X-Request-Id"));
        assertThat(response.<Map<String, Object>>path("$.errors[0].extensions")).containsOnlyKeys("code", "correlationId", "classification");
        assertThat(response.body())
                .doesNotContain("secret detail")
                .doesNotContain("RuntimeException")
                .doesNotContain("java.lang")
                .doesNotContain("ProbeController")
                .doesNotContain("at com.gezgin");
    }

    @Test
    void beanValidationFailureListsFieldAndRule() {
        GraphQlResponse response = graphql("{ validationFailure(input: { name: \"\", age: 3 }) }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<List<Map<String, String>>>path("$.errors[0].extensions.fields"))
                .containsExactlyInAnyOrder(
                        Map.of("field", "name", "rule", "NotBlank"),
                        Map.of("field", "age", "rule", "Min"));
    }

    @Test
    void validInputPassesValidation() {
        assertThat(graphql("{ validationFailure(input: { name: \"Ayse\", age: 30 }) }")
                .<String>path("$.data.validationFailure")).isEqualTo("Ayse");
    }

    // --- Requests rejected by graphql-java itself (API_CONTRACT section 11) -------------------------

    @Test
    void syntaxErrorMapsToValidationFailed() {
        GraphQlResponse response = graphql("{ ping ");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>path("$.errors[0].message")).isNotBlank();
        // Outside the dev profile the rejection has no locations and a generic text (P6-02 MINOR-3).
        assertThat(response.<List<Object>>path("$.errors[0].locations")).isEmpty();
    }

    @Test
    void unknownFieldMapsToValidationFailed() {
        GraphQlResponse response = graphql("{ doesNotExist }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void invalidDateTimeVariableMapsToValidationFailed() {
        GraphQlResponse response = graphql(
                "query($at: DateTime!) { echoTime(at: $at) }", Map.of("at", "2026-01-15T10:00:00+03:00"), null);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void dateTimeRoundTripsThroughTheEndpoint() {
        GraphQlResponse response = graphql(
                "query($at: DateTime!) { echoTime(at: $at) }", Map.of("at", "2026-01-15T10:00:00Z"), null);

        assertThat(response.<String>path("$.data.echoTime")).isEqualTo("2026-01-15T10:00:00.000Z");
    }

    @Test
    void overDeepQueryIsRejected() {
        GraphQlResponse response = graphql(nestedTreeQuery(20));

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>path("$.errors[0].message")).containsIgnoringCase("depth");
        assertThat(response.value("$.data")).isNull();
    }

    @Test
    void queryWithinTheDepthLimitIsExecuted() {
        GraphQlResponse response = graphql(nestedTreeQuery(8));

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.<String>path("$.data.tree.value")).isEqualTo("n29");
    }

    @Test
    void overComplexQueryIsRejected() {
        // One root field with many aliased leaves: complexity grows while the root-field limit is not involved.
        StringBuilder query = new StringBuilder("{ tree {");
        for (int i = 0; i < 600; i++) {
            query.append(" a").append(i).append(": value");
        }
        GraphQlResponse response = graphql(query.append(" } }").toString());

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>path("$.errors[0].message")).containsIgnoringCase("complexity");
    }

    // --- No schema names in rejections outside the dev profile (ARCHITECTURE section 6, P6-02 MINOR-3) --------------

    private static final List<String> SCHEMA_NAMES = List.of("adminUsers", "AdminUser", "Query", "Mutation", "whoAmI",
            "foo", "bogusArgument", "doesNotExist", "String", "Int", "Account", "Boolean");

    private void assertGenericRejection(GraphQlResponse response) {
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>path("$.errors[0].message")).isEqualTo("The request is not valid");
        assertThat(response.<List<Object>>path("$.errors[0].locations")).isEmpty();
        for (String name : SCHEMA_NAMES) {
            assertThat(response.body()).as("response must not contain " + name).doesNotContain(name);
        }
        assertThat(response.body().toLowerCase()).doesNotContain("did you mean").doesNotContain("suggest");
    }

    @Test
    void anAnonymousRequestForAnAdminFieldRevealsNoSchemaName_ARCH6() {
        assertGenericRejection(graphql("{ adminUsers { x } }"));
    }

    @Test
    void anUnknownArgumentRevealsNoNameAndNeverASuggestion_ARCH6() {
        assertGenericRejection(graphql("{ whoAmI(bogusArgument: 1) }"));
        assertGenericRejection(graphql("{ whoAmx }"));
        assertGenericRejection(graphql("{ doesNotExist(foo: \"x\") { id } }"));
    }

    @Test
    void aVariableThatCannotBeCoercedRevealsNoNameOrValue_ARCH6() {
        GraphQlResponse response = graphql(
                "query($at: DateTime!) { echoTime(at: $at) }", Map.of("at", "not-a-time"), null);

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<String>path("$.errors[0].message")).isEqualTo("The request is not valid");
        assertThat(response.body()).doesNotContain("not-a-time").doesNotContain("DateTime").doesNotContain("echoTime");
    }

    // --- Correlation id -----------------------------------------------------------------------------

    @Test
    void wellFormedIncomingRequestIdIsKeptAndEchoed() {
        GraphQlResponse response = graphql("{ explode }", Map.of(), null, Map.of("X-Request-Id", "client-req-12345"));

        assertThat(response.header("X-Request-Id")).isEqualTo("client-req-12345");
        assertThat(response.<String>path("$.errors[0].extensions.correlationId")).isEqualTo("client-req-12345");
    }

    @Test
    void malformedIncomingRequestIdIsReplaced() {
        GraphQlResponse response = graphql("{ ping }", Map.of(), null, Map.of("X-Request-Id", "bad id with spaces"));

        assertThat(response.header("X-Request-Id")).isNotEqualTo("bad id with spaces").isNotBlank();
    }

    @Test
    void everyResponseCarriesARequestId() {
        assertThat(graphql("{ ping }").header("X-Request-Id")).isNotBlank();
        assertThat(get("/actuator/health").header("X-Request-Id")).isNotBlank();
    }

    private static String nestedTreeQuery(int depth) {
        StringBuilder query = new StringBuilder("{ tree ");
        for (int i = 0; i < depth; i++) {
            query.append("{ value child ");
        }
        query.append("{ value }");
        query.append(" }".repeat(depth));
        return query.append(" }").toString();
    }
}
