package com.gezgin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.SharedPostgres;
import graphql.introspection.Introspection;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The {@code dev} profile switches introspection and GraphiQL on (and nothing else relevant to
 * security). The database is replaced by the test container so no local stack is needed.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
class DevProfileIT {

    @LocalServerPort
    int port;

    @Autowired
    Environment environment;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.register(registry);
        com.gezgin.support.TestMediaDirectory.register(registry);
    }

    private HttpResponse<String> call(HttpRequest.Builder request) throws Exception {
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void introspectionIsEnabledInDevelopment() throws Exception {
        assertThat(environment.getProperty("spring.graphql.schema.introspection.enabled", Boolean.class)).isTrue();
        // Spring Boot applies the setting JVM-wide (graphql-java static flag), so another cached test
        // context may have changed it; restore what this context configured before querying.
        Introspection.enabledJvmWide(true);

        HttpResponse<String> response = call(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/graphql"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"query\":\"{ __schema { queryType { name } } }\"}")));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"queryType\"").contains("Query").doesNotContain("errors");
    }

    @Test
    void theServerListensOnLoopbackOnlyByDefault_MINOR7() {
        assertThat(environment.getProperty("server.address")).isEqualTo("127.0.0.1");
    }


    @Test
    void engineRejectionsKeepTheStandardMessageAndLocationsInDevelopment_MINORR3() throws Exception {
        for (String query : new String[] {"{ ping ", "{ doesNotExist }"}) {
            HttpResponse<String> response = call(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/graphql"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"query\":\"" + query + "\"}")));

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).as(query).contains("VALIDATION_FAILED").doesNotContain("The request is not valid")
                    .containsPattern("\"line\":1").contains("\"locations\":[{");
        }
    }
    @Test
    void graphiqlIsServedInDevelopment() throws Exception {
        HttpResponse<String> response = call(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/graphiql?path=/graphql")).GET());

        assertThat(response.statusCode()).isIn(200, 302);
    }
}
