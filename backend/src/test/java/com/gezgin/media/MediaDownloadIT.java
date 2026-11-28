package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.ImageFixtures;
import com.gezgin.support.MediaTestBase;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * GET /api/media/files/{key}: headers, 404, and the access decision of ARCHITECTURE section 6 (a bearer token and the
 * visibility of the owning content on every request, BR-17.5).
 */
class MediaDownloadIT extends MediaTestBase {

    @Autowired
    MediaStorage storage;

    private void attachAs(Rest upload, String type, UUID targetId) {
        jdbc.update("UPDATE media_object SET attached_to_type = ?, attached_to_id = ? WHERE id = ?::uuid", type,
                targetId, upload.json("$.id"));
    }

    private void makePrivate(TestUser user) {
        jdbc.update("UPDATE user_profile SET is_private = TRUE WHERE user_id = ?", user.id());
    }

    @Test
    void theOwnerGetsTheStoredBytesWithSafeHeaders_API8() {
        TestUser user = createSignedInUser();
        Rest upload = uploadFile(user.accessToken(), "p.jpg", "image/jpeg", ImageFixtures.jpeg(300, 200));

        Rest display = download(user.accessToken(), upload.json("$.url"));
        Rest thumbnail = download(user.accessToken(), upload.json("$.thumbnailUrl"));

        assertThat(display.status()).isEqualTo(200);
        assertThat(display.header("Content-Type")).isEqualTo("image/jpeg");
        assertThat(display.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(display.header("Cache-Control")).contains("private").contains("max-age=86400").doesNotContain("public");
        assertThat(display.header("Content-Disposition")).isEqualTo("inline");
        assertThat(display.header("Content-Length")).isEqualTo(String.valueOf(display.body().length));
        assertThat(display.body()).isEqualTo(storage.get(keyOf(upload.json("$.url"))).orElseThrow());
        assertThat(thumbnail.status()).isEqualTo(200);
        assertThat(thumbnail.body()).isEqualTo(storage.get(keyOf(upload.json("$.thumbnailUrl"))).orElseThrow());
        assertThat(thumbnail.body()).isNotEqualTo(display.body());
    }

    @Test
    void anUnknownKeyIsNotFoundWithAJsonBody_API8() {
        TestUser user = createSignedInUser();

        for (String key : new String[] {"A".repeat(43), "short", "not$valid", "a.b.c"}) {
            Rest response = download(user.accessToken(), "/api/media/files/" + key);
            assertThat(response.status()).as(key).isEqualTo(404);
            assertThat(response.text()).as(key).isEqualTo("{\"code\":\"NOT_FOUND\"}");
        }
    }

    @Test
    void aFileWithoutARowIsNotServedEvenIfItExistsInTheStore_BR17_5() {
        TestUser user = createSignedInUser();
        String key = MediaService.newKey();
        storage.put(key, ImageFixtures.jpeg(10, 10));

        assertThat(download(user.accessToken(), "/api/media/files/" + key).status()).isEqualTo(404);
    }

    @Test
    void downloadsNeedAValidBearerToken_ARCH6() {
        TestUser user = createSignedInUser();
        Rest upload = uploadJpeg(user.accessToken());
        String url = upload.json("$.url");

        for (String token : new String[] {null, "garbage"}) {
            Rest response = download(token, url);
            assertThat(response.status()).isEqualTo(401);
            assertThat(response.header("Content-Type")).startsWith("application/json");
            assertThat(response.text()).isEqualTo("{\"code\":\"UNAUTHENTICATED\"}");
        }
        // An unknown key without a token is 401 as well: the answer never tells whether a key exists.
        assertThat(download(null, "/api/media/files/" + "A".repeat(43)).status()).isEqualTo(401);
    }

    @Test
    void anUnattachedUploadIsPrivateToItsOwner_BR17_3() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        Rest upload = uploadJpeg(owner.accessToken());

        assertThat(download(owner.accessToken(), upload.json("$.url")).status()).isEqualTo(200);
        assertThat(download(other.accessToken(), upload.json("$.url")).status()).isEqualTo(404);
        assertThat(download(other.accessToken(), upload.json("$.thumbnailUrl")).status()).isEqualTo(404);
    }

    @Test
    void anAvatarIsVisibleToEverySignedInUserEvenOfAPrivateAccount_BR12_7() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        Rest upload = uploadJpeg(owner.accessToken());
        attachAs(upload, "AVATAR", owner.id());
        makePrivate(owner);

        assertThat(download(other.accessToken(), upload.json("$.url")).status()).isEqualTo(200);
        assertThat(download(other.accessToken(), upload.json("$.thumbnailUrl")).status()).isEqualTo(200);
    }

    @Test
    void aSuspendedOwnersImagesAreNotFound_BR12_10() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        Rest upload = uploadJpeg(owner.accessToken());
        attachAs(upload, "COVER", owner.id());
        assertThat(download(other.accessToken(), upload.json("$.url")).status()).isEqualTo(200);

        jdbc.update("UPDATE user_account SET suspended_at = ? WHERE id = ?",
                OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC), owner.id());

        assertThat(download(other.accessToken(), upload.json("$.url")).status()).isEqualTo(404);
    }

    @Test
    void aCheckInPhotoFollowsTheVisibilityOfTheOwnersContentAtEveryRequest_BR17_5() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        Rest upload = uploadJpeg(owner.accessToken());
        attachAs(upload, "CHECKIN", UUID.randomUUID());
        String url = upload.json("$.url");

        // Public owner: anyone signed in may see the photo, and the URL is handed out.
        assertThat(download(viewer.accessToken(), url).status()).isEqualTo(200);

        // The owner turns private later: the URL the viewer already holds stops working at once.
        makePrivate(owner);
        assertThat(download(viewer.accessToken(), url).status()).isEqualTo(404);
        assertThat(download(viewer.accessToken(), upload.json("$.thumbnailUrl")).status()).isEqualTo(404);
        assertThat(download(owner.accessToken(), url).status()).isEqualTo(200);

        // Public again: visible again.
        jdbc.update("UPDATE user_profile SET is_private = FALSE WHERE user_id = ?", owner.id());
        assertThat(download(viewer.accessToken(), url).status()).isEqualTo(200);
    }

    @Test
    void aDeletedObjectIsNoLongerServed_BR17_3() {
        TestUser owner = createSignedInUser();
        Rest upload = uploadJpeg(owner.accessToken());
        String url = upload.json("$.url");
        jdbc.update("DELETE FROM media_object");

        assertThat(download(owner.accessToken(), url).status()).isEqualTo(404);
    }
}
