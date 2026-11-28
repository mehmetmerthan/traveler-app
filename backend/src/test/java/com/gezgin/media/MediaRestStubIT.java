package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.IntegrationTestBase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * The REST media contract stubs (API_CONTRACT section 8): 401 with a JSON body without a token,
 * 501 NOT_IMPLEMENTED with one, and no other media path is open.
 */
class MediaRestStubIT extends IntegrationTestBase {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String BOUNDARY = "gezgin-boundary";

    private HttpResponse<String> upload(String token) throws Exception {
        String body = "--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\n"
                + "Content-Type: image/jpeg\r\n\r\nnot-really-an-image\r\n--" + BOUNDARY + "--\r\n";
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl() + "/api/media"))
                .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> download(String token) throws Exception {
        HttpRequest.Builder request =
                HttpRequest.newBuilder(URI.create(baseUrl() + "/api/media/files/abc123")).GET();
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void uploadWithoutTokenIsUnauthenticatedWithAJsonBody() throws Exception {
        HttpResponse<String> response = upload(null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/json");
        assertThat(response.body()).contains("\"code\":\"UNAUTHENTICATED\"");
    }

    @Test
    void uploadWithAnInvalidTokenIsUnauthenticated() throws Exception {
        assertThat(upload("garbage").statusCode()).isEqualTo(401);
    }

    @Test
    void uploadWithTokenIsNotImplemented() throws Exception {
        HttpResponse<String> response = upload(createSignedInUser().accessToken());

        assertThat(response.statusCode()).isEqualTo(501);
        assertThat(response.body()).contains("\"code\":\"NOT_IMPLEMENTED\"");
    }

    @Test
    void downloadWithoutTokenIsUnauthenticatedAndWithTokenNotImplemented() throws Exception {
        HttpResponse<String> anonymous = download(null);
        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(anonymous.body()).contains("\"code\":\"UNAUTHENTICATED\"");

        HttpResponse<String> response = download(createSignedInUser().accessToken());
        assertThat(response.statusCode()).isEqualTo(501);
        assertThat(response.body()).contains("\"code\":\"NOT_IMPLEMENTED\"");
    }

    @Test
    void otherMediaPathsStayDenied() {
        assertThat(get("/api/media").status()).isEqualTo(401);
        assertThat(get("/api/media/files").status()).isEqualTo(401);
        assertThat(get("/api/media/files/a/b").status()).isEqualTo(401);
        assertThat(get("/api/media/other").status()).isEqualTo(401);
    }
}
