package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.MediaTestBase;
import org.junit.jupiter.api.Test;

/**
 * The security surface of the REST media paths (API_CONTRACT sections 8 and 11): exactly {@code POST /api/media} and
 * {@code GET /api/media/files/{key}} are opened, both need a token, and no other media path is reachable.
 * (The class kept its P2-04 name; the 501 stubs it asserted are gone, the behaviour is in the other media tests.)
 */
class MediaRestStubIT extends MediaTestBase {

    @Test
    void uploadWithoutATokenIsUnauthenticatedWithAJsonBody() {
        Rest response = post(null, "multipart/form-data; boundary=" + BOUNDARY, multipart(), true);

        assertThat(response.status()).isEqualTo(401);
        assertThat(response.header("Content-Type")).startsWith("application/json");
        assertThat(response.text()).isEqualTo("{\"code\":\"UNAUTHENTICATED\"}");
    }

    @Test
    void uploadWithAnInvalidTokenIsUnauthenticated() {
        assertThat(post("garbage", "multipart/form-data; boundary=" + BOUNDARY, multipart(), true).status()).isEqualTo(401);
    }

    @Test
    void aSuspendedUsersTokenStopsWorkingForMedia() {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", user.id());

        assertThat(uploadJpeg(user.accessToken()).status()).isEqualTo(401);
    }

    @Test
    void downloadWithoutATokenIsUnauthenticatedWithAJsonBody() {
        Rest anonymous = download(null, "/api/media/files/abc123");

        assertThat(anonymous.status()).isEqualTo(401);
        assertThat(anonymous.text()).isEqualTo("{\"code\":\"UNAUTHENTICATED\"}");
    }

    @Test
    void otherMediaPathsAndMethodsStayDenied() {
        assertThat(get("/api/media").status()).isEqualTo(401);
        assertThat(get("/api/media/files").status()).isEqualTo(401);
        assertThat(get("/api/media/files/a/b").status()).isEqualTo(401);
        assertThat(get("/api/media/other").status()).isEqualTo(401);
        TestUser user = createSignedInUser();
        assertThat(post(user.accessToken(), "application/json", new byte[0], true).status()).isEqualTo(400);
    }
}
