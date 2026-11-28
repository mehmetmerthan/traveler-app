package com.gezgin.support;

import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Helpers for tests that call the REST media endpoints over real HTTP. */
public abstract class MediaTestBase extends IntegrationTestBase {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    public static final String BOUNDARY = "gezgin-test-boundary";

    /** A raw HTTP answer. */
    public record Rest(int status, Map<String, List<String>> headers, byte[] body) {

        public String text() {
            return new String(body, StandardCharsets.UTF_8);
        }

        public String header(String name) {
            return headers.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(name))
                    .flatMap(e -> e.getValue().stream()).findFirst().orElse(null);
        }

        public <T> T json(String path) {
            return JsonPath.read(text(), path);
        }
    }

    /** One multipart part. */
    public record Part(String name, String filename, String contentType, byte[] content) {}

    public static byte[] multipart(Part... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Part part : parts) {
            out.writeBytes(("--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"" + part.name() + "\""
                    + (part.filename() == null ? "" : "; filename=\"" + part.filename() + "\"") + "\r\n"
                    + (part.contentType() == null ? "" : "Content-Type: " + part.contentType() + "\r\n") + "\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            out.writeBytes(part.content());
            out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.writeBytes(("--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    /** Uploads one file as {@code multipart/form-data} to {@code <baseUrl>/api/media}. */
    public static Rest postMultipart(String baseUrl, String token, String filename, String contentType, byte[] content) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/media"))
                .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                .POST(HttpRequest.BodyPublishers.ofByteArray(multipart(new Part("file", filename, contentType, content))));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return send(request.build());
    }

    protected Rest uploadFile(String token, String filename, String contentType, byte[] content) {
        return post(token, "multipart/form-data; boundary=" + BOUNDARY,
                multipart(new Part("file", filename, contentType, content)), true);
    }

    protected Rest uploadJpeg(String token) {
        return uploadFile(token, "photo.jpg", "image/jpeg", ImageFixtures.jpeg(64, 48));
    }

    /** POSTs a body to {@code /api/media}; {@code withLength} false sends it chunked. */
    protected Rest post(String token, String contentType, byte[] body, boolean withLength) {
        return postTo("/api/media", token, contentType, body, withLength);
    }

    /** POSTs to an arbitrary raw path (for example a percent-encoded spelling of the media path). */
    protected Rest postTo(String path, String token, String contentType, byte[] body, boolean withLength) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl() + path))
                .header("Content-Type", contentType)
                .POST(withLength ? HttpRequest.BodyPublishers.ofByteArray(body)
                        : HttpRequest.BodyPublishers.fromPublisher(HttpRequest.BodyPublishers.ofByteArray(body)));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return send(request.build());
    }

    /** GETs a media URL exactly as the API returned it. */
    protected Rest download(String token, String url) {
        String target = url.startsWith("http") ? url : baseUrl() + url;
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(target)).GET();
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return send(request.build());
    }

    private static Rest send(HttpRequest request) {
        try {
            HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
            return new Rest(response.statusCode(), response.headers().map(), response.body());
        } catch (Exception e) {
            throw new IllegalStateException("HTTP call failed", e);
        }
    }

    /** A valid access token for the user at the current test-clock time (the tokens of earlier calls may have expired). */
    protected String freshToken(TestUser user) {
        return signedToken(TEST_TOKEN_SECRET, "gezgin", user.id(), user.sessionId(), "USER",
                clock.instant().plus(java.time.Duration.ofMinutes(15)));
    }

    /** The last path segment of a media URL: its storage key. */
    protected static String keyOf(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }

    protected static UUID idOf(Rest upload) {
        return UUID.fromString(upload.json("$.id"));
    }
}
