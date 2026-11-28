package com.gezgin.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import graphql.introspection.Introspection;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/** API_CONTRACT sections 3 and 5: deny by default, GraphQL stays HTTP 200. */
class AuthorizationIT extends IntegrationTestBase {

    @Autowired
    Environment environment;

    @Test
    void protectedQueryWithoutTokenIsUnauthenticatedWithHttp200() {
        GraphQlResponse response = graphql("{ protectedPing }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(response.value("$.data")).isNull();
    }

    @Test
    void protectedMutationWithoutTokenIsUnauthenticated() {
        GraphQlResponse response = graphql("mutation { protectedMutation }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void aFieldWithoutPublicOperationIsDeniedEvenWhenMixedWithAPublicOne() {
        GraphQlResponse response = graphql("{ ping protectedPing }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.value("$.data.ping")).isNull();
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void invalidAndTamperedTokensContinueAsAnonymousNotHttp401() {
        String foreign = signedToken("another-signing-key-0123456789-0123456789", "gezgin", UUID.randomUUID(), "USER",
                clock.instant().plus(Duration.ofMinutes(5)));

        for (String token : new String[] {"garbage", "a.b.c", foreign}) {
            GraphQlResponse response = graphql("{ protectedPing }", token);
            assertThat(response.status()).as("status for token %s", token).isEqualTo(200);
            assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
        }
    }

    @Test
    void expiredTokenIsUnauthenticatedWithHttp200() {
        String token = createSignedInUser().accessToken();
        assertThat(graphql("{ protectedPing }", token).<String>path("$.data.protectedPing"))
                .isEqualTo("protected-pong");

        clock.advance(Duration.ofMinutes(16));

        GraphQlResponse response = graphql("{ protectedPing }", token);
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void validTokenReachesProtectedFieldsAndIdentifiesTheUser() {
        TestUser signedIn = createSignedInUser();
        UUID user = signedIn.id();
        String token = signedIn.accessToken();

        assertThat(graphql("{ protectedPing }", token).<String>path("$.data.protectedPing"))
                .isEqualTo("protected-pong");
        assertThat(graphql("{ whoAmI }", token).<String>path("$.data.whoAmI")).isEqualTo(user.toString());
        assertThat(graphql("mutation { protectedMutation }", token).<String>path("$.data.protectedMutation"))
                .isEqualTo("protected-mutation");
    }

    @Test
    void publicOperationsDeclaredWithTheAnnotationWorkAnonymously() {
        assertThat(graphql("{ publicProbe }").<String>path("$.data.publicProbe")).isEqualTo("public-pong");
        assertThat(graphql("mutation { publicMutation }").<String>path("$.data.publicMutation"))
                .isEqualTo("public-mutation");
    }

    @Test
    void everyOtherHttpPathIsDenied() {
        assertThat(get("/").status()).isEqualTo(401);
        assertThat(get("/api/media").status()).isEqualTo(401);
        assertThat(get("/actuator/env").status()).isEqualTo(401);
        assertThat(get("/actuator/info").status()).isEqualTo(401);
        assertThat(get("/graphql").status()).isEqualTo(401);
    }

    @Test
    void introspectionIsDisabledOutsideDevelopment() {
        assertThat(environment.getProperty("spring.graphql.schema.introspection.enabled", Boolean.class)).isFalse();
        // Spring Boot applies the setting JVM-wide (graphql-java static flag), so another cached test
        // context may have changed it; restore what this context configured before querying.
        Introspection.enabledJvmWide(false);

        GraphQlResponse response = graphql("{ __schema { queryType { name } } }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.value("$.errors")).isNotNull();
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.value("$.data.__schema")).isNull();
    }

    @Test
    void graphiqlIsNotServedOutsideDevelopment() {
        // Not served: the error dispatch is itself denied by the chain, so the status is 401, not 404.
        GraphQlResponse response = get("/graphiql");
        assertThat(response.status()).isIn(401, 404);
        assertThat(response.body()).doesNotContainIgnoringCase("graphiql");
    }
}
