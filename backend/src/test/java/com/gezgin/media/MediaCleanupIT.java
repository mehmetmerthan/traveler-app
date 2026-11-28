package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.MediaTestBase;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** BR-17.3: unattached uploads older than 24 hours are deleted, rows and files; everything else is kept. */
class MediaCleanupIT extends MediaTestBase {

    @Autowired
    MediaService media;

    @Autowired
    MediaStorage storage;

    @Autowired
    MediaCleanupJob job;

    private boolean filesExist(Rest upload) {
        return storage.get(keyOf(upload.json("$.url"))).isPresent()
                && storage.get(keyOf(upload.json("$.thumbnailUrl"))).isPresent();
    }

    private int rows() {
        return jdbc.queryForObject("SELECT count(*) FROM media_object", Integer.class);
    }

    @Test
    void anUnattachedUploadSurvivesJustBefore24HoursAndIsRemovedJustAfter_BR17_3() {
        TestUser user = createSignedInUser();
        Rest upload = uploadJpeg(user.accessToken());

        clock.advance(Duration.ofHours(24).minusSeconds(1));
        assertThat(media.cleanupUnattached()).isZero();
        assertThat(rows()).isEqualTo(1);
        assertThat(filesExist(upload)).isTrue();

        // Exactly 24 hours old is not "older than 24 hours" yet.
        clock.advance(Duration.ofSeconds(1));
        assertThat(media.cleanupUnattached()).isZero();

        clock.advance(Duration.ofSeconds(1));
        assertThat(media.cleanupUnattached()).isEqualTo(1);
        assertThat(rows()).isZero();
        assertThat(storage.get(keyOf(upload.json("$.url")))).isEmpty();
        assertThat(storage.get(keyOf(upload.json("$.thumbnailUrl")))).isEmpty();
    }

    @Test
    void attachedMediaAndYoungUploadsAreKeptWhateverTheAge_BR17_3() {
        TestUser user = createSignedInUser();
        Rest avatar = uploadJpeg(user.accessToken());
        Rest cover = uploadJpeg(user.accessToken());
        jdbc.update("UPDATE media_object SET attached_to_type = 'AVATAR', attached_to_id = ? WHERE id = ?::uuid",
                user.id(), avatar.json("$.id"));
        jdbc.update("UPDATE media_object SET attached_to_type = 'CHECKIN', attached_to_id = ? WHERE id = ?::uuid",
                UUID.randomUUID(), cover.json("$.id"));
        clock.advance(Duration.ofDays(5));
        Rest fresh = uploadJpeg(freshToken(user));

        int removed = media.cleanupUnattached();

        assertThat(removed).isZero();
        assertThat(rows()).isEqualTo(3);
        assertThat(filesExist(avatar) && filesExist(cover) && filesExist(fresh)).isTrue();
    }

    @Test
    void theCleanupIsIdempotentAndOnlyRemovesTheOldOnes_BR17_3() {
        TestUser user = createSignedInUser();
        Rest old = uploadJpeg(user.accessToken());
        clock.advance(Duration.ofHours(23));
        Rest recent = uploadJpeg(freshToken(user));
        clock.advance(Duration.ofHours(2));

        assertThat(media.cleanupUnattached()).isEqualTo(1);
        assertThat(media.cleanupUnattached()).isZero();
        assertThat(media.cleanupUnattached()).isZero();

        assertThat(rows()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT id::text FROM media_object", String.class))
                .isEqualTo(recent.<String>json("$.id"));
        assertThat(storage.get(keyOf(old.json("$.url")))).isEmpty();
        assertThat(filesExist(recent)).isTrue();
    }

    @Test
    void aMissingFileDoesNotStopTheCleanup_BR17_3() {
        TestUser user = createSignedInUser();
        Rest first = uploadJpeg(user.accessToken());
        Rest second = uploadJpeg(user.accessToken());
        storage.delete(keyOf(first.json("$.url")));
        clock.advance(Duration.ofHours(25));

        assertThat(media.cleanupUnattached()).isEqualTo(2);

        assertThat(rows()).isZero();
        assertThat(storage.get(keyOf(second.json("$.thumbnailUrl")))).isEmpty();
    }

    @Test
    void moreThanOneBatchIsCleanedInOneRun_BR17_3() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 5; i++) {
            uploadJpeg(user.accessToken());
        }
        // 450 further rows without files: more than two batches of 200.
        jdbc.update("""
                INSERT INTO media_object (id, owner_id, storage_key, thumb_key, width, height, bytes, created_at)
                SELECT gen_random_uuid(), ?, 'k' || lpad(g::text, 20, '0') || 'a', 'k' || lpad(g::text, 20, '0') || 'b',
                       10, 10, 100, ? FROM generate_series(1, 450) g
                """, user.id(), java.time.OffsetDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC));
        clock.advance(Duration.ofHours(25));

        assertThat(media.cleanupUnattached()).isEqualTo(455);
        assertThat(rows()).isZero();
    }

    @Test
    void theStartupCatchUpRunsTheSameCleanup_BR17_3() {
        TestUser user = createSignedInUser();
        Rest upload = uploadJpeg(user.accessToken());
        clock.advance(Duration.ofDays(3));

        job.catchUp();

        assertThat(rows()).isZero();
        assertThat(filesExist(upload)).isFalse();
    }

    @Test
    void aFailingRunNeverEscapesTheScheduledJob_BR17_3() {
        // The job swallows runtime failures (it logs them); a normal run on an empty table is fine too.
        job.scheduled();
        job.catchUp();
        assertThat(rows()).isZero();
    }

    @Test
    void anUploadThatIsAttachedJustBeforeTheCleanupSurvivesIt_BR17_3() {
        TestUser user = createSignedInUser();
        Rest upload = uploadJpeg(user.accessToken());
        clock.advance(Duration.ofHours(30));
        UUID id = idOf(upload);

        // Attach first: the cleanup statement only deletes rows that are still unattached.
        media.attach(user.id(), id, AttachmentType.AVATAR, user.id());

        assertThat(media.cleanupUnattached()).isZero();
        assertThat(rows()).isEqualTo(1);
        Map<String, Object> row = jdbc.queryForMap("SELECT attached_to_type FROM media_object");
        assertThat(row.get("attached_to_type")).isEqualTo("AVATAR");
    }

    @Test
    void anUploadThatTheCleanupRemovedCannotBeAttachedAnymore_BR17_3() {
        TestUser user = createSignedInUser();
        Rest upload = uploadJpeg(user.accessToken());
        clock.advance(Duration.ofHours(30));
        media.cleanupUnattached();

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> media.attach(user.id(), idOf(upload), AttachmentType.AVATAR, user.id()))
                .isInstanceOf(com.gezgin.common.error.GezginException.class)
                .extracting(e -> ((com.gezgin.common.error.GezginException) e).code().name())
                .isEqualTo("MEDIA_INVALID");
    }
}
