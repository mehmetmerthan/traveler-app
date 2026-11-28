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

    private static String bodyOfSize(int size) {
        String prefix = "{\"query\":\"{ ping }\",\"variables\":{\"pad\":\"";
        String suffix = "\"}}";
        int pad = size - prefix.length() - suffix.length();
        return prefix + "x".repeat(pad) + suffix;
    }

    private HttpResponse<String> declaredPost(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/graphql"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aBodyOfExactly64KiBIsAcceptedAndOneByteMoreIsRefusedWhetherDeclaredOrChunked() throws Exception {
        String exactly = bodyOfSize(65_536);
        String oneOver = bodyOfSize(65_537);
        assertThat(exactly.getBytes(StandardCharsets.UTF_8)).hasSize(65_536);

        assertThat(declaredPost(exactly).statusCode()).isEqualTo(200);
        assertThat(chunkedPost(exactly).statusCode()).isEqualTo(200);
        assertThat(declaredPost(oneOver).statusCode()).isEqualTo(413);
        HttpResponse<String> chunkedOver = chunkedPost(oneOver);
        assertThat(chunkedOver.statusCode()).isEqualTo(413);
        assertThat(chunkedOver.body()).contains("VALIDATION_FAILED");
    }

    @Test
    void anUnknownRequestCharsetFallsBackToUtf8InsteadOfAnUncaughtException() throws Exception {
        assertThat(RequestSizeLimitFilter.charsetOf("no-such-charset")).isEqualTo(StandardCharsets.UTF_8);
        assertThat(RequestSizeLimitFilter.charsetOf("\"\"bad name")).isEqualTo(StandardCharsets.UTF_8);
        assertThat(RequestSizeLimitFilter.charsetOf(null)).isEqualTo(StandardCharsets.UTF_8);
        assertThat(RequestSizeLimitFilter.charsetOf("ISO-8859-1")).isEqualTo(StandardCharsets.ISO_8859_1);

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/graphql"))
                .header("Content-Type", "application/json; charset=no-such-charset")
                .POST(HttpRequest.BodyPublishers.fromPublisher(
                        HttpRequest.BodyPublishers.ofString("{\"query\":\"{ ping }\"}", StandardCharsets.UTF_8)))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isLessThan(500);
    }

    @Test
    void anEncodedSpellingOfTheGraphqlPathDoesNotSkipTheSizeCap() throws Exception {
        for (String path : new String[] {"/%67raphql", "/graph%71l", "/%67%72%61%70%68%71%6c"}) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + path))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(bodyOfSize(65_537), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).as(path).isEqualTo(413);
            assertThat(response.body()).contains("VALIDATION_FAILED");
        }
    }

    @Test
    void inlineFragmentsDoNotHideRootFieldsEither() {
        String ten = IntStream.range(0, 10).mapToObj(i -> "a" + i + ": ping").collect(Collectors.joining(" "));
        String eleven = IntStream.range(0, 11).mapToObj(i -> "a" + i + ": ping").collect(Collectors.joining(" "));

        GraphQlResponse accepted = graphql("{ ... on Query { " + ten + " } }");
        GraphQlResponse refused = graphql("{ ... on Query { " + eleven + " } }");
        GraphQlResponse split = graphql("{ ... on Query { " + ten + " } ... { extra: ping } }");

        assertThat(accepted.value("$.errors")).isNull();
        assertThat(refused.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(split.errorCode()).isEqualTo("VALIDATION_FAILED");
    }
}
