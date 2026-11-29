package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** BR-3.2, BR-4.3, BR-22.1, BR-22.3, BR-22.4: concurrent requests of one user end in consistent data. */
class CheckInConcurrencyIT extends CheckInTestBase {

    private static final int THREADS = 8;

    /** Runs the actions at the same moment on separate threads and returns their results in order. */
    private <T> List<T> concurrently(List<Callable<T>> actions) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(actions.size());
        try {
            CountDownLatch ready = new CountDownLatch(actions.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> action : actions) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return action.call();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(120, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void relaxLimits() {
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 100, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 100, null);
    }

    @Test
    void concurrentDuplicateRequestsEndInOneCheckIn_BR3_2_BR22_1() throws Exception {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            calls.add(() -> create(user, input));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        assertThat(checkInRows(user.id())).isEqualTo(1);
        long originals = 0;
        for (GraphQlResponse response : responses) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
            assertThat((String) response.path("$.data.createCheckIn.checkIn.id"))
                    .isEqualTo(responses.get(0).path("$.data.createCheckIn.checkIn.id"));
            if (!(Boolean) response.path("$.data.createCheckIn.isReplay")) {
                originals++;
            }
        }
        assertThat(originals).as("exactly one request did the work").isEqualTo(1);
        assertThat(events.created).hasSize(1);
        assertThat(stats(user.id())).containsEntry("checkin_count", 1).containsEntry("unique_place_count", 1);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void concurrentCheckInsAtTheSamePlaceKeepTheCountersAndGiveOneFirstVisit_BR22_3_BR22_4() throws Exception {
        TestUser user = createSignedInUser();
        relaxLimits();
        UUID place = placeIstanbul();
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            calls.add(() -> create(user, input(place)));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        for (GraphQlResponse response : responses) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
        }
        assertThat(checkInRows(user.id())).isEqualTo(THREADS);
        assertThat(rows("SELECT visit_count FROM user_place_visit WHERE user_id = ?", user.id())).isEqualTo(THREADS);
        assertThat(stats(user.id())).containsEntry("checkin_count", THREADS).containsEntry("unique_place_count", 1)
                .containsEntry("city_count", 1).containsEntry("country_count", 1);
        assertThat(events.created).hasSize(THREADS);
        assertThat(events.created.stream().filter(CheckInCreated::firstVisitToPlace).count())
                .as("only one check-in is the first visit to the place").isEqualTo(1);
        assertThat(events.created.stream().filter(CheckInCreated::firstVisitToCity).count()).isEqualTo(1);
        assertThat(events.created.stream().filter(CheckInCreated::firstVisitToCountry).count()).isEqualTo(1);
        // Only the first one in time escapes the cooldown.
        assertThat(events.created.stream().filter(CheckInCreated::scoringEligible).count()).isEqualTo(1);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void concurrentCheckInsAtNewPlacesCountEachPlaceAndTheCityOnce_BR22_3() throws Exception {
        TestUser user = createSignedInUser();
        relaxLimits();
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            UUID place = place("Spot " + i + UUID.randomUUID(), ISTANBUL_LAT + i * 0.01, ISTANBUL_LNG);
            calls.add(() -> create(user, input(place)));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        for (GraphQlResponse response : responses) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
        }
        assertThat(stats(user.id())).containsEntry("checkin_count", THREADS).containsEntry("unique_place_count", THREADS)
                .containsEntry("city_count", 1).containsEntry("country_count", 1);
        assertThat(events.created.stream().filter(CheckInCreated::firstVisitToPlace).count()).isEqualTo(THREADS);
        assertThat(events.created.stream().filter(CheckInCreated::firstVisitToCity).count()).isEqualTo(1);
        assertThat(events.created.stream().filter(CheckInCreated::firstVisitToCountry).count()).isEqualTo(1);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void theRateLimitHoldsUnderConcurrency_BR3_7() throws Exception {
        TestUser user = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 3, null);
        UUID place = placeIstanbul();
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            calls.add(() -> create(user, input(place)));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        long limited = responses.stream().filter(r -> "RATE_LIMITED".equals(r.errorCodeOrNull())).count();
        assertThat(checkInRows(user.id())).isEqualTo(3);
        assertThat(limited).isEqualTo(THREADS - 3);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void concurrentCreatesAndDeletesKeepTheCountersEqualToTheCheckIns_BR22_3() throws Exception {
        TestUser user = createSignedInUser();
        relaxLimits();
        List<UUID> existing = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            existing.add(createOk(user, place("Old " + i + UUID.randomUUID(), ISTANBUL_LAT + i * 0.01, ISTANBUL_LNG)));
        }
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (UUID id : existing) {
            calls.add(() -> delete(user, id));
        }
        for (int i = 0; i < 4; i++) {
            UUID place = place("New " + i + UUID.randomUUID(), ISTANBUL_LAT + (i + 4) * 0.01, ISTANBUL_LNG);
            calls.add(() -> create(user, input(place)));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        for (GraphQlResponse response : responses) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
        }
        assertThat(rows("SELECT count(*) FROM checkin WHERE user_id = ? AND deleted_at IS NULL", user.id())).isEqualTo(4);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void concurrentDeletesOfOneCheckInDeleteItOnce_BR6_2() throws Exception {
        TestUser user = createSignedInUser();
        UUID checkIn = createOk(user, placeIstanbul());
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            calls.add(() -> delete(user, checkIn));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        for (GraphQlResponse response : responses) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
        }
        assertThat(events.deleted).hasSize(1);
        assertThat(stats(user.id())).containsEntry("checkin_count", 0).containsEntry("unique_place_count", 0);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void anEditRacingADeleteEndsDeletedWithoutErrorsOtherThanNotFound_BR6_1() throws Exception {
        TestUser user = createSignedInUser();
        UUID checkIn = createOk(user, placeIstanbul());
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        calls.add(() -> delete(user, checkIn));
        for (int i = 0; i < 3; i++) {
            Map<String, Object> change = new HashMap<>();
            change.put("checkInId", checkIn.toString());
            change.put("caption", "edit " + i);
            calls.add(() -> update(user, change));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        assertThat(responses.get(0).value("$.errors")).isNull();
        for (GraphQlResponse response : responses.subList(1, responses.size())) {
            String code = response.errorCodeOrNull();
            assertThat(code == null || code.equals("NOT_FOUND")).as(response.body()).isTrue();
        }
        assertThat(rows("SELECT count(*) FROM checkin WHERE id = ? AND deleted_at IS NOT NULL", checkIn)).isEqualTo(1);
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void differentUsersDoNotBlockEachOther_BR22_3() throws Exception {
        UUID place = placeIstanbul();
        List<TestUser> users = new ArrayList<>();
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            TestUser user = createSignedInUser();
            users.add(user);
            calls.add(() -> create(user, input(place)));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        for (GraphQlResponse response : responses) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
        }
        for (TestUser user : users) {
            assertThat(stats(user.id())).containsEntry("checkin_count", 1);
        }
    }
}
