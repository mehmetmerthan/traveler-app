package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.text.TextFolding;
import com.gezgin.media.MediaStorage;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.ImageFixtures;
import com.gezgin.support.MediaTestBase;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** BR-16.11, DATA_MODEL section 9, D-049: deleting an account removes its check-ins, photos and visits and nothing of others. */
class CheckInErasureIT extends IdentityTestBase {

    @Autowired
    MediaStorage storage;

    private UUID place(String name, double lat, double lng) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude,
                                   longitude, admin_area, province_code, country_code, last_synced_at, created_at)
                VALUES (?, 'GOOGLE', ?, ?, ?, ?, 'OTHER', ?, ?, 'Istanbul', '34', 'TR', ?, ?)""",
                id, "ref-" + id, name, TextFolding.fold(name), TextFolding.fold(name), lat, lng,
                OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC), OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        return id;
    }

    private UUID photo(String token) {
        MediaTestBase.Rest upload = MediaTestBase.postMultipart(baseUrl(), token, "p.jpg", "image/jpeg",
                ImageFixtures.jpeg(64, 48));
        assertThat(upload.status()).isEqualTo(201);
        return UUID.fromString(upload.json("$.id"));
    }

    private void checkIn(String token, UUID place, List<UUID> photos) {
        double[] at = jdbc.queryForObject("SELECT latitude, longitude FROM place WHERE id = ?",
                (rs, n) -> new double[] {rs.getDouble(1), rs.getDouble(2)}, place);
        Map<String, Object> position = new HashMap<>();
        position.put("latitude", at[0]);
        position.put("longitude", at[1]);
        position.put("accuracyMeters", 10.0);
        position.put("isMocked", false);
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", place.toString());
        input.put("position", position);
        input.put("caption", "hello");
        input.put("mediaIds", photos.stream().map(UUID::toString).toList());
        GraphQlResponse response = graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { isReplay } }""",
                Map.of("input", input), token);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    @Test
    void deletingAnAccountRemovesItsCheckInsPhotosAndVisitsOnly_BR16_11() {
        Session leaving = registerVerified("leaving.traveler", "leaving.traveler@example.com");
        Session staying = registerVerified("staying.traveler", "staying.traveler@example.com");
        UUID shared = place("Shared " + UUID.randomUUID(), 41.0, 29.0);
        UUID other = place("Other " + UUID.randomUUID(), 41.01, 29.0);
        UUID leavingPhoto = photo(leaving.accessToken());
        UUID stayingPhoto = photo(staying.accessToken());
        checkIn(leaving.accessToken(), shared, List.of(leavingPhoto));
        checkIn(leaving.accessToken(), other, List.of());
        checkIn(staying.accessToken(), shared, List.of(stayingPhoto));
        Map<String, Object> leavingKeys =
                jdbc.queryForMap("SELECT storage_key, thumb_key FROM media_object WHERE id = ?", leavingPhoto);
        Map<String, Object> stayingKeys =
                jdbc.queryForMap("SELECT storage_key, thumb_key FROM media_object WHERE id = ?", stayingPhoto);
        assertThat(storage.get((String) leavingKeys.get("storage_key"))).isPresent();

        GraphQlResponse response = deleteAccount(PASSWORD, leaving.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(count("SELECT count(*) FROM checkin WHERE user_id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM user_place_visit WHERE user_id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM checkin_photo cp JOIN media_object m ON m.id = cp.media_id WHERE m.owner_id = ?",
                leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM media_object WHERE id = ?", leavingPhoto)).isZero();
        assertThat(storage.get((String) leavingKeys.get("storage_key"))).isEmpty();
        assertThat(storage.get((String) leavingKeys.get("thumb_key"))).isEmpty();

        // Nothing of the other user, and the places themselves stay.
        assertThat(count("SELECT count(*) FROM checkin WHERE user_id = ?", staying.userId())).isEqualTo(1);
        assertThat(count("SELECT visit_count FROM user_place_visit WHERE user_id = ?", staying.userId())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM checkin_photo WHERE media_id = ?", stayingPhoto)).isEqualTo(1);
        assertThat(storage.get((String) stayingKeys.get("storage_key"))).isPresent();
        assertThat(count("SELECT count(*) FROM place WHERE id IN (?, ?)", shared, other)).isEqualTo(2);
        assertThat(count("SELECT checkin_count FROM user_stats WHERE user_id = ?", staying.userId())).isEqualTo(1);
    }

    private static final int ROUNDS = 4;

    private static void assertClean(GraphQlResponse response) {
        String code = response.errorCodeOrNull();
        assertThat(code == null || code.equals("UNAUTHENTICATED") || code.equals("NOT_FOUND"))
                .as(response.body()).isTrue();
    }

    private <T> List<T> race(List<java.util.concurrent.Callable<T>> actions) throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(actions.size());
        try {
            java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            List<java.util.concurrent.Future<T>> futures = new java.util.ArrayList<>();
            for (java.util.concurrent.Callable<T> action : actions) {
                futures.add(pool.submit(() -> {
                    go.await();
                    return action.call();
                }));
            }
            go.countDown();
            List<T> results = new java.util.ArrayList<>();
            for (java.util.concurrent.Future<T> future : futures) {
                results.add(future.get(60, java.util.concurrent.TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void accountDeletionRacingACheckInNeverDeadlocksAndLeavesNothing_BR16_11() throws Exception {
        UUID shared = place("Race " + UUID.randomUUID(), 41.0, 29.0);
        for (int round = 0; round < ROUNDS; round++) {
            Session user = registerVerified("racer.create" + round, "racer.create" + round + "@example.com");
            UUID photo = photo(user.accessToken());
            List<GraphQlResponse> results = race(List.of(
                    () -> createRaw(user.accessToken(), shared, List.of(photo)),
                    () -> deleteAccount(PASSWORD, user.accessToken())));

            assertClean(results.get(0));
            assertThat(results.get(1).value("$.errors")).as(results.get(1).body()).isNull();
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", user.userId())).isZero();
            assertThat(count("SELECT count(*) FROM checkin WHERE user_id = ?", user.userId())).isZero();
            assertThat(count("SELECT count(*) FROM media_object WHERE owner_id = ?", user.userId())).isZero();
            assertThat(count("SELECT count(*) FROM user_place_visit WHERE user_id = ?", user.userId())).isZero();
        }
    }

    @Test
    void accountDeletionRacingAnEditNeverDeadlocks_BR16_11() throws Exception {
        UUID shared = place("Race " + UUID.randomUUID(), 41.0, 29.0);
        for (int round = 0; round < ROUNDS; round++) {
            Session user = registerVerified("racer.edit" + round, "racer.edit" + round + "@example.com");
            UUID old = photo(user.accessToken());
            checkIn(user.accessToken(), shared, List.of(old));
            UUID checkIn = jdbc.queryForObject("SELECT id FROM checkin WHERE user_id = ?", UUID.class, user.userId());
            UUID fresh = photo(user.accessToken());
            Map<String, Object> change = new HashMap<>();
            change.put("checkInId", checkIn.toString());
            change.put("caption", "edited");
            change.put("mediaIds", List.of(fresh.toString()));
            List<GraphQlResponse> results = race(List.of(
                    () -> graphql("""
                            mutation($input: UpdateCheckInInput!) { updateCheckIn(input: $input) { checkIn { id } } }""",
                            Map.of("input", change), user.accessToken()),
                    () -> deleteAccount(PASSWORD, user.accessToken())));

            assertClean(results.get(0));
            assertThat(results.get(1).value("$.errors")).as(results.get(1).body()).isNull();
            assertThat(count("SELECT count(*) FROM checkin WHERE user_id = ?", user.userId())).isZero();
            assertThat(count("SELECT count(*) FROM media_object WHERE owner_id = ?", user.userId())).isZero();
        }
    }

    private GraphQlResponse createRaw(String token, UUID place, List<UUID> photos) {
        double[] at = jdbc.queryForObject("SELECT latitude, longitude FROM place WHERE id = ?",
                (rs, n) -> new double[] {rs.getDouble(1), rs.getDouble(2)}, place);
        Map<String, Object> position = new HashMap<>();
        position.put("latitude", at[0]);
        position.put("longitude", at[1]);
        position.put("accuracyMeters", 10.0);
        position.put("isMocked", false);
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", place.toString());
        input.put("position", position);
        input.put("mediaIds", photos.stream().map(UUID::toString).toList());
        return graphql("mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { isReplay } }",
                Map.of("input", input), token);
    }
}
