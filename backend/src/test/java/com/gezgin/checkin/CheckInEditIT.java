package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.media.MediaStorage;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** BR-6.1, BR-4.8, D-056 (7): editing the caption and the photos of a check-in, who may, and what never changes. */
class CheckInEditIT extends CheckInTestBase {

    @Autowired
    MediaStorage storage;

    private static Map<String, Object> change(UUID checkIn) {
        Map<String, Object> input = new HashMap<>();
        input.put("checkInId", checkIn.toString());
        return input;
    }

    private UUID upload(TestUser user) {
        return idOf(uploadJpeg(token(user)));
    }

    private CheckInPhotos createWithPhotos(TestUser user, int count) {
        List<UUID> media = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            media.add(upload(user));
        }
        Map<String, Object> input = input(placeIstanbul());
        input.put("mediaIds", media.stream().map(UUID::toString).toList());
        input.put("caption", "original");
        return new CheckInPhotos(createOk(user, input), media);
    }

    private record CheckInPhotos(UUID id, List<UUID> media) {}

    // ---- caption -------------------------------------------------------------------------------------

    @Test
    void theOwnerChangesTheCaptionAndEditedAtIsSet_BR6_1() {
        TestUser user = createSignedInUser();
        UUID checkIn = createOk(user, placeIstanbul());
        clock.advance(Duration.ofMinutes(7));
        Map<String, Object> input = change(checkIn);
        input.put("caption", "  New words  ");

        GraphQlResponse response = update(user, input);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((String) response.path("$.data.updateCheckIn.checkIn.caption")).isEqualTo("New words");
        assertThat((String) response.path("$.data.updateCheckIn.checkIn.editedAt")).isEqualTo("2026-01-15T10:07:00.000Z");
        assertThat((String) response.path("$.data.updateCheckIn.checkIn.createdAt")).isEqualTo("2026-01-15T10:00:00.000Z");
        assertThat((Boolean) response.path("$.data.updateCheckIn.checkIn.viewerCanEdit")).isTrue();
    }

    @Test
    void aNullCaptionKeepsAndAnEmptyCaptionClears_D056() {
        TestUser user = createSignedInUser();
        Map<String, Object> create = input(placeIstanbul());
        create.put("caption", "keep me");
        UUID checkIn = createOk(user, create);

        Map<String, Object> keep = change(checkIn);
        keep.put("caption", null);
        keep.put("mediaIds", List.of());
        GraphQlResponse kept = update(user, keep);
        assertThat((String) kept.path("$.data.updateCheckIn.checkIn.caption")).isEqualTo("keep me");
        assertThat(kept.value("$.data.updateCheckIn.checkIn.editedAt")).as("nothing changed").isNull();

        Map<String, Object> clear = change(checkIn);
        clear.put("caption", "");
        GraphQlResponse cleared = update(user, clear);
        assertThat(cleared.value("$.data.updateCheckIn.checkIn.caption")).isNull();
        assertThat(cleared.value("$.data.updateCheckIn.checkIn.editedAt")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT caption FROM checkin WHERE id = ?", String.class, checkIn)).isNull();
    }

    @Test
    void aCallThatChangesNothingLeavesEditedAtAlone_D056() {
        TestUser user = createSignedInUser();
        Map<String, Object> create = input(placeIstanbul());
        create.put("caption", "same");
        UUID checkIn = createOk(user, create);
        clock.advance(Duration.ofMinutes(5));
        Map<String, Object> input = change(checkIn);
        input.put("caption", "same");

        GraphQlResponse response = update(user, input);

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.value("$.data.updateCheckIn.checkIn.editedAt")).isNull();
    }

    @Test
    void theCaptionLimitAppliesWhenEditing_BR3_3() {
        TestUser user = createSignedInUser();
        UUID checkIn = createOk(user, placeIstanbul());
        Map<String, Object> input = change(checkIn);
        input.put("caption", "x".repeat(501));

        GraphQlResponse response = update(user, input);

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("caption");
        settings.set(Settings.CHECKIN_CAPTION_MAX_LENGTH, 600, null);
        assertThat(update(user, input).value("$.errors")).isNull();
    }

    // ---- permissions ---------------------------------------------------------------------------------

    @Test
    void anotherUserGetsForbiddenOnAVisibleCheckIn_BR6_1() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = createOk(owner, placeIstanbul());
        Map<String, Object> input = change(checkIn);
        input.put("caption", "hijack");

        assertThat(update(other, input).errorCode()).isEqualTo("FORBIDDEN");
        assertThat(jdbc.queryForObject("SELECT caption FROM checkin WHERE id = ?", String.class, checkIn)).isNull();
    }

    @Test
    void forbiddenComesBeforeValidation_BR6_1() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = createOk(owner, placeIstanbul());
        Map<String, Object> input = change(checkIn);
        input.put("caption", "x".repeat(501));

        assertThat(update(other, input).errorCode()).isEqualTo("FORBIDDEN");
    }

    @Test
    void unknownDeletedAndHiddenCheckInsAreNotFoundBeforeForbidden_BR6_1() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID visible = createOk(owner, placeIstanbul());
        Map<String, Object> unknown = change(UUID.randomUUID());
        unknown.put("caption", "x");
        assertThat(update(owner, unknown).errorCode()).isEqualTo("NOT_FOUND");

        // Hidden by privacy: the other user cannot even learn that it exists.
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", owner.id());
        Map<String, Object> hidden = change(visible);
        hidden.put("caption", "x");
        assertThat(update(other, hidden).errorCode()).isEqualTo("NOT_FOUND");
        jdbc.update("UPDATE user_profile SET is_private = false WHERE user_id = ?", owner.id());

        // Deleted: not found for the owner and for everyone else.
        assertThat(delete(owner, visible).value("$.errors")).isNull();
        assertThat(update(owner, hidden).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(update(other, hidden).errorCode()).isEqualTo("NOT_FOUND");

        Map<String, Object> malformed = new HashMap<>();
        malformed.put("checkInId", "nope");
        assertThat(update(owner, malformed).errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    // ---- photos --------------------------------------------------------------------------------------

    @Test
    void thePhotoListIsReplacedKeepingByCurrentIdAddingNewAndRemovingTheRest_D056() {
        TestUser user = createSignedInUser();
        CheckInPhotos created = createWithPhotos(user, 3);
        UUID a = created.media().get(0);
        UUID b = created.media().get(1);
        UUID c = created.media().get(2);
        UUID fresh = upload(user);
        Map<String, Object> keysOfB = jdbc.queryForMap("SELECT storage_key, thumb_key FROM media_object WHERE id = ?", b);
        clock.advance(Duration.ofMinutes(3));
        Map<String, Object> input = change(created.id());
        // New order: the new photo first, then c and a; b is removed.
        input.put("mediaIds", List.of(fresh.toString(), c.toString(), a.toString()));

        GraphQlResponse response = update(user, input);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(response.<List<String>>path("$.data.updateCheckIn.checkIn.photos[*].id"))
                .containsExactly(fresh.toString(), c.toString(), a.toString());
        assertThat((String) response.path("$.data.updateCheckIn.checkIn.editedAt")).isEqualTo("2026-01-15T10:03:00.000Z");
        assertThat(jdbc.queryForMap("SELECT attached_to_type, attached_to_id FROM media_object WHERE id = ?", fresh))
                .containsEntry("attached_to_type", "CHECKIN").containsEntry("attached_to_id", created.id());
        // The removed photo is gone: row now, files after the commit.
        assertThat(rows("SELECT count(*) FROM media_object WHERE id = ?", b)).isZero();
        assertThat(storage.get((String) keysOfB.get("storage_key"))).isEmpty();
        assertThat(storage.get((String) keysOfB.get("thumb_key"))).isEmpty();
        assertThat(jdbc.queryForList("SELECT media_id FROM checkin_photo WHERE checkin_id = ? ORDER BY position",
                UUID.class, created.id())).containsExactly(fresh, c, a);
    }

    @Test
    void reorderingOnlyKeepsEveryPhoto_D056() {
        TestUser user = createSignedInUser();
        CheckInPhotos created = createWithPhotos(user, 2);
        Map<String, Object> input = change(created.id());
        input.put("mediaIds", List.of(created.media().get(1).toString(), created.media().get(0).toString()));

        GraphQlResponse response = update(user, input);

        assertThat(response.<List<String>>path("$.data.updateCheckIn.checkIn.photos[*].id"))
                .containsExactly(created.media().get(1).toString(), created.media().get(0).toString());
        assertThat(rows("SELECT count(*) FROM media_object WHERE owner_id = ?", user.id())).isEqualTo(2);
    }

    @Test
    void anEmptyListRemovesAllPhotosAndANullListKeepsThem_D056() {
        TestUser user = createSignedInUser();
        CheckInPhotos created = createWithPhotos(user, 2);
        Map<String, Object> keep = change(created.id());
        keep.put("caption", "changed");
        assertThat(update(user, keep).<List<String>>path("$.data.updateCheckIn.checkIn.photos[*].id")).hasSize(2);

        Map<String, Object> clear = change(created.id());
        clear.put("mediaIds", List.of());
        GraphQlResponse response = update(user, clear);

        assertThat(response.<List<String>>path("$.data.updateCheckIn.checkIn.photos[*].id")).isEmpty();
        assertThat(rows("SELECT count(*) FROM media_object WHERE owner_id = ?", user.id())).isZero();
        assertThat(rows("SELECT count(*) FROM checkin_photo WHERE checkin_id = ?", created.id())).isZero();
    }

    @Test
    void badMediaChangesNothingAtAll_BR3_3() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        CheckInPhotos created = createWithPhotos(user, 2);
        UUID mine = upload(user);
        UUID foreign = upload(other);
        UUID attachedElsewhere = createWithPhotos(user, 1).media().get(0);

        for (List<UUID> ids : List.of(List.of(mine, foreign), List.of(mine, attachedElsewhere),
                List.of(mine, mine), List.of(UUID.randomUUID()))) {
            Map<String, Object> input = change(created.id());
            input.put("caption", "must not apply");
            input.put("mediaIds", ids.stream().map(UUID::toString).toList());
            GraphQlResponse response = update(user, input);
            assertThat(response.errorCode()).as(ids.toString()).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("mediaIds");
        }

        assertThat(jdbc.queryForObject("SELECT caption FROM checkin WHERE id = ?", String.class, created.id()))
                .isEqualTo("original");
        assertThat(jdbc.queryForList("SELECT media_id FROM checkin_photo WHERE checkin_id = ? ORDER BY position",
                UUID.class, created.id())).containsExactlyElementsOf(created.media());
        assertThat(rows("SELECT count(*) FROM media_object WHERE id = ? AND attached_to_type IS NULL", mine)).isEqualTo(1);
    }

    @Test
    void thePhotoLimitAppliesWhenEditing_BR3_3() {
        TestUser user = createSignedInUser();
        UUID checkIn = createOk(user, placeIstanbul());
        List<String> six = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            six.add(upload(user).toString());
        }
        Map<String, Object> input = change(checkIn);
        input.put("mediaIds", six);

        assertThat(update(user, input).errorCode()).isEqualTo("VALIDATION_FAILED");

        input.put("mediaIds", six.subList(0, 5));
        assertThat(update(user, input).<List<String>>path("$.data.updateCheckIn.checkIn.photos[*].id")).hasSize(5);
    }

    // ---- what editing never changes --------------------------------------------------------------------

    @Test
    void editingNeverChangesScoringAwardsOrCounters_BR4_8() {
        TestUser user = createSignedInUser();
        UUID badge = UUID.randomUUID();
        events.whenCreated(event -> {
            event.awards().addPoints(PointReason.CHECKIN_BASE, 10);
            event.awards().addNewBadge(badge);
        });
        CheckInPhotos created = createWithPhotos(user, 1);
        Map<String, Object> before = jdbc.queryForMap(
                "SELECT scoring_eligible, ineligible_reason, awards::text AS awards, created_at, distance_m FROM checkin WHERE id = ?",
                created.id());
        Map<String, Object> statsBefore = stats(user.id());
        int created1 = events.created.size();
        Map<String, Object> input = change(created.id());
        input.put("caption", "edited");
        input.put("mediaIds", List.of(upload(user).toString()));

        assertThat(update(user, input).value("$.errors")).isNull();

        assertThat(jdbc.queryForMap(
                "SELECT scoring_eligible, ineligible_reason, awards::text AS awards, created_at, distance_m FROM checkin WHERE id = ?",
                created.id())).isEqualTo(before);
        assertThat(stats(user.id())).isEqualTo(statsBefore);
        assertThat(events.created).hasSize(created1);
        assertThat(events.deleted).isEmpty();
    }
}
