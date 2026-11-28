package com.gezgin.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** ARCHITECTURE section 6: root-field limit and request size cap, for known-length and chunked bodies. */
class RequestLimitsIT extends IntegrationTestBase {

    private static String aliased(int count) {
        return "{ " + IntStream.range(0, count).mapToObj(i -> "a" + i + ": ping").collect(Collectors.joining(" ")) + " }";
    }

    private HttpResponse<String> chunkedPost(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/graphql"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.fromPublisher(
                        HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void tenRootFieldsAreAcceptedAndElevenAreRejectedWithAliasesCountedIndividually() {
        GraphQlResponse ten = graphql(aliased(10));
        GraphQlResponse eleven = graphql(aliased(11));

        assertThat(ten.value("$.errors")).isNull();
        assertThat(ten.<String>path("$.data.a9")).isEqualTo("pong");
        assertThat(eleven.status()).isEqualTo(200);
        assertThat(eleven.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(eleven.value("$.data")).isNull();
    }

    @Test
    void fragmentsDoNotHideRootFields() {
        String fields = IntStream.range(0, 11).mapToObj(i -> "a" + i + ": ping").collect(Collectors.joining(" "));

        GraphQlResponse response = graphql("{ ...F } fragment F on Query { " + fields + " }");

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void aChunkedBodyOverTheLimitIsRefusedCleanly() throws Exception {
        String body = "{\"query\":\"{ ping }\",\"variables\":{\"pad\":\"" + "x".repeat(100_000) + "\"}}";

        HttpResponse<String> response = chunkedPost(body);

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(response.body()).contains("VALIDATION_FAILED").doesNotContain("Exception");
    }

    @Test
    void aSmallChunkedBodyStillWorks() throws Exception {
        HttpResponse<String> response = chunkedPost("{\"query\":\"{ ping }\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("pong");
    }
}
