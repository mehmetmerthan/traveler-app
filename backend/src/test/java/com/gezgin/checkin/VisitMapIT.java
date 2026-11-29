package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * PRD section 16 (MAP-1 to MAP-8), BR-1.3, BR-1.6, BR-6.2, BR-12.7, D-056, D-060: the visit map queries, their counting, their
 * privacy shaping and their cost for a user with thousands of check-ins.
 */
@Import(VisitMapIT.StatementCounting.class)
class VisitMapIT extends CheckInTestBase {

    /** Counts the statements that the application prepares or creates on its connections. */
    static final AtomicInteger STATEMENTS = new AtomicInteger();

    @TestConfiguration
    static class StatementCounting {
        @Bean
        static BeanPostProcessor statementCountingDataSource() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof DataSource dataSource && !Proxy.isProxyClass(bean.getClass())) {
                        return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {DataSource.class},
                                (proxy, method, args) -> {
                                    Object result = invoke(dataSource, method, args);
                                    return result instanceof Connection connection ? countingConnection(connection) : result;
                                });
                    }
                    return bean;
                }
            };
        }

        private static Connection countingConnection(Connection connection) {
            InvocationHandler handler = (proxy, method, args) -> {
                if (method.getName().equals("prepareStatement") || method.getName().equals("createStatement")) {
                    STATEMENTS.incrementAndGet();
                }
                return invoke(connection, method, args);
            };
            return (Connection) Proxy.newProxyInstance(StatementCounting.class.getClassLoader(),
                    new Class<?>[] {Connection.class}, handler);
        }

        private static Object invoke(Object target, java.lang.reflect.Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    private static final String PLACES = """
            query($userId: ID!) { visitedPlaces(userId: $userId) {
              placeId name category latitude longitude visitCount firstVisitAt lastVisitAt } }""";
    private static final String REGIONS = """
            query($userId: ID!) { visitedRegions(userId: $userId) {
              cities { key name provinceCode countryCode placesCount lastVisitAt }
              countries { countryCode name placesCount lastVisitAt } } }""";

    private static java.time.Instant instant(String value) {
        return java.time.Instant.parse(value);
    }

    private GraphQlResponse places(TestUser viewer, Object userId) {
        return graphql(PLACES, Map.of("userId", userId.toString()), token(viewer));
    }

    private GraphQlResponse regions(TestUser viewer, Object userId) {
        return graphql(REGIONS, Map.of("userId", userId.toString()), token(viewer));
    }

    private GraphQlResponse regions(TestUser viewer, UUID userId, String language) {
        return graphql(REGIONS, Map.of("userId", userId.toString()), token(viewer), Map.of("Accept-Language", language));
    }

    // ---- visitedPlaces ------------------------------------------------------------------------------

    @Test
    void severalVisitsCollapseIntoOneEntryWithTheRightCountAndDates_BR1_6() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID ankara = placeAnkara();
        createOk(user, istanbul);
        var firstAt = clock.instant();
        clock.advance(Duration.ofDays(1));
        createOk(user, istanbul);
        clock.advance(Duration.ofDays(1));
        createOk(user, istanbul);
        var lastAt = clock.instant();
        clock.advance(Duration.ofDays(1));
        createOk(user, ankara);
        var ankaraAt = clock.instant();

        GraphQlResponse response = places(user, user.id());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        List<String> ids = response.path("$.data.visitedPlaces[*].placeId");
        assertThat(ids).as("one entry per place, most recent first").containsExactly(ankara.toString(), istanbul.toString());
        assertThat((Integer) response.path("$.data.visitedPlaces[1].visitCount")).isEqualTo(3);
        assertThat(instant(response.path("$.data.visitedPlaces[1].firstVisitAt"))).isEqualTo(firstAt);
        assertThat(instant(response.path("$.data.visitedPlaces[1].lastVisitAt"))).isEqualTo(lastAt);
        assertThat((Integer) response.path("$.data.visitedPlaces[0].visitCount")).isEqualTo(1);
        assertThat(instant(response.path("$.data.visitedPlaces[0].lastVisitAt"))).isEqualTo(ankaraAt);
        assertThat((String) response.path("$.data.visitedPlaces[0].category")).isEqualTo("OTHER");
        double[] at = positionOf(ankara);
        assertThat((Double) response.path("$.data.visitedPlaces[0].latitude")).isEqualTo(at[0]);
        assertThat((Double) response.path("$.data.visitedPlaces[0].longitude")).isEqualTo(at[1]);
        assertThat((String) response.path("$.data.visitedPlaces[0].name")).startsWith("Ankara ");
    }

    @Test
    void deletedCheckInsAreExcludedAndAPlaceWithoutVisitsDisappears_BR6_2() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID ankara = placeAnkara();
        UUID first = createOk(user, istanbul);
        var firstAt = clock.instant();
        clock.advance(Duration.ofDays(1));
        UUID second = createOk(user, istanbul);
        clock.advance(Duration.ofDays(1));
        UUID only = createOk(user, ankara);

        assertThat(delete(user, second).value("$.errors")).isNull();
        assertThat(delete(user, only).value("$.errors")).isNull();
        GraphQlResponse afterDeletes = places(user, user.id());

        assertThat(afterDeletes.<List<String>>path("$.data.visitedPlaces[*].placeId")).containsExactly(istanbul.toString());
        assertThat((Integer) afterDeletes.path("$.data.visitedPlaces[0].visitCount")).isEqualTo(1);
        assertThat(instant(afterDeletes.path("$.data.visitedPlaces[0].firstVisitAt"))).isEqualTo(firstAt);
        assertThat(instant(afterDeletes.path("$.data.visitedPlaces[0].lastVisitAt"))).isEqualTo(firstAt);

        assertThat(delete(user, first).value("$.errors")).isNull();
        assertThat(places(user, user.id()).<List<Object>>path("$.data.visitedPlaces")).isEmpty();
        GraphQlResponse emptyRegions = regions(user, user.id());
        assertThat(emptyRegions.<List<Object>>path("$.data.visitedRegions.cities")).isEmpty();
        assertThat(emptyRegions.<List<Object>>path("$.data.visitedRegions.countries")).isEmpty();
        assertCountersMatchTheCheckIns(user.id());
    }

    @Test
    void aUserWithoutCheckInsHasAnEmptyMap() {
        TestUser user = createSignedInUser();

        assertThat(places(user, user.id()).<List<Object>>path("$.data.visitedPlaces")).isEmpty();
        assertThat(regions(user, user.id()).<List<Object>>path("$.data.visitedRegions.cities")).isEmpty();
    }

    // ---- visitedRegions -----------------------------------------------------------------------------

    @Test
    void citiesAndCountriesFollowBR1_3AndEqualTheCounters_D060() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.advance(Duration.ofDays(1));
        createOk(user, placeNorth());
        clock.advance(Duration.ofDays(1));
        createOk(user, placeAnkara());
        clock.advance(Duration.ofDays(1));
        createOk(user, place("Munich A", 48.1351, 11.5820, "DE", "Bavaria", null, null));
        clock.advance(Duration.ofDays(1));
        createOk(user, place("Munich B", 48.2351, 11.5820, "DE", " bavaria ", null, null));
        var germanyAt = clock.instant();
        clock.advance(Duration.ofDays(1));
        createOk(user, placeBerlin());
        var berlinAt = clock.instant();
        // Places without a province (Turkey) or without an administrative area (elsewhere) belong to no city but to a country.
        clock.advance(Duration.ofDays(1));
        createOk(user, place("No province", 38.0, 27.0, "TR", "Izmir", null, null));
        clock.advance(Duration.ofDays(1));
        createOk(user, place("No area", 48.8566, 2.3522, "FR", null, null, null));
        var franceAt = clock.instant();

        GraphQlResponse response = regions(user, user.id(), "en");

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        List<Map<String, Object>> cities = response.path("$.data.visitedRegions.cities");
        assertThat(cities).extracting(c -> (String) c.get("key"))
                .containsExactlyInAnyOrder("34", "06", "DE:Bavaria", "DE:Berlin");
        assertThat(cities.stream().filter(c -> "34".equals(c.get("key"))).findFirst().orElseThrow())
                .containsEntry("name", "İstanbul").containsEntry("provinceCode", "34").containsEntry("countryCode", "TR")
                .containsEntry("placesCount", 2);
        Map<String, Object> bavaria = cities.stream().filter(c -> "DE:Bavaria".equals(c.get("key"))).findFirst().orElseThrow();
        assertThat(bavaria).containsEntry("name", "Bavaria").containsEntry("placesCount", 2).containsEntry("countryCode", "DE");
        assertThat(bavaria.get("provinceCode")).isNull();
        assertThat(instant((String) bavaria.get("lastVisitAt"))).isEqualTo(germanyAt);
        assertThat(cities.get(0)).as("most recently visited city first").containsEntry("key", "DE:Berlin");
        assertThat(instant((String) cities.get(0).get("lastVisitAt"))).isEqualTo(berlinAt);

        List<Map<String, Object>> countries = response.path("$.data.visitedRegions.countries");
        assertThat(countries).extracting(c -> (String) c.get("countryCode")).containsExactly("FR", "TR", "DE");
        assertThat(countries.get(0)).containsEntry("name", "France").containsEntry("placesCount", 1);
        assertThat(instant((String) countries.get(0).get("lastVisitAt"))).isEqualTo(franceAt);
        assertThat(countries.get(2)).containsEntry("name", "Germany").containsEntry("placesCount", 3);
        assertThat(countries.get(1)).containsEntry("placesCount", 4);

        // The sets agree with the counters kept by the check-in pipeline (BR-1.3 and the user_stats columns).
        Map<String, Object> stats = stats(user.id());
        assertThat(cities).hasSize(((Number) stats.get("city_count")).intValue());
        assertThat(countries).hasSize(((Number) stats.get("country_count")).intValue());
        assertThat(this.<List<Object>>placesOf(user)).hasSize(((Number) stats.get("unique_place_count")).intValue());
        assertCountersMatchTheCheckIns(user.id());
    }

    private <T> T placesOf(TestUser user) {
        return places(user, user.id()).path("$.data.visitedPlaces");
    }

    @Test
    void countryNamesFollowTheRequestLanguage_D056() {
        TestUser user = createSignedInUser();
        createOk(user, placeBerlin());

        String english = regions(user, user.id(), "en-US,en;q=0.9").path("$.data.visitedRegions.countries[0].name");
        String turkish = regions(user, user.id(), "tr").path("$.data.visitedRegions.countries[0].name");
        String defaulted = regions(user, user.id(), "fr").path("$.data.visitedRegions.countries[0].name");

        assertThat(english).isEqualTo("Germany");
        assertThat(turkish).isEqualTo("Almanya");
        assertThat(defaulted).as("the default language is Turkish").isEqualTo("Almanya");
    }

    @Test
    void theCityOfAnotherUserAfterADeletionAgreesWithTheCounters_D060() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.advance(Duration.ofDays(1));
        UUID north = createOk(user, placeNorth());
        clock.advance(Duration.ofDays(1));
        UUID berlin = createOk(user, placeBerlin());

        delete(user, north);
        delete(user, berlin);
        GraphQlResponse response = regions(user, user.id());

        assertThat(response.<List<Map<String, Object>>>path("$.data.visitedRegions.cities"))
                .singleElement().satisfies(c -> assertThat(c).containsEntry("key", "34").containsEntry("placesCount", 1));
        assertThat(response.<List<String>>path("$.data.visitedRegions.countries[*].countryCode")).containsExactly("TR");
        assertCountersMatchTheCheckIns(user.id());
    }

    // ---- privacy ------------------------------------------------------------------------------------

    @Test
    void theOwnMapIsAlwaysShownAndAPublicMapIsShownToOthers_BR12_7() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(owner, place);

        assertThat(places(other, owner.id()).<List<String>>path("$.data.visitedPlaces[*].placeId"))
                .containsExactly(place.toString());
        assertThat(regions(other, owner.id()).<List<Object>>path("$.data.visitedRegions.cities")).hasSize(1);

        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", owner.id());

        assertThat(places(owner, owner.id()).<List<Object>>path("$.data.visitedPlaces")).hasSize(1);
        assertThat(regions(owner, owner.id()).<List<Object>>path("$.data.visitedRegions.countries")).hasSize(1);
    }

    @Test
    void aHiddenMapIsEmptyWithoutAnError_D056() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        createOk(owner, placeIstanbul());
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", owner.id());

        GraphQlResponse hiddenPlaces = places(other, owner.id());
        GraphQlResponse hiddenRegions = regions(other, owner.id());

        assertThat(hiddenPlaces.value("$.errors")).as(hiddenPlaces.body()).isNull();
        assertThat(hiddenPlaces.<List<Object>>path("$.data.visitedPlaces")).isEmpty();
        assertThat(hiddenRegions.value("$.errors")).as(hiddenRegions.body()).isNull();
        assertThat(hiddenRegions.<List<Object>>path("$.data.visitedRegions.cities")).isEmpty();
        assertThat(hiddenRegions.<List<Object>>path("$.data.visitedRegions.countries")).isEmpty();
    }

    @Test
    void unknownSuspendedAndMalformedUsersAreRejected_API7() {
        TestUser viewer = createSignedInUser();
        TestUser suspended = createSignedInUser();
        createOk(suspended, placeIstanbul());
        jdbc.update("UPDATE user_account SET suspended_at = ? WHERE id = ?",
                java.sql.Timestamp.from(clock.instant()), suspended.id());

        assertThat(places(viewer, UUID.randomUUID()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(regions(viewer, UUID.randomUUID()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(places(viewer, suspended.id()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(regions(viewer, suspended.id()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(places(viewer, "junk").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(regions(viewer, "junk").errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    // ---- efficiency ---------------------------------------------------------------------------------

    @Test
    void thousandsOfPlacesAreServedWithAConstantNumberOfStatements_PRF() {
        TestUser small = createSignedInUser();
        createOk(small, placeIstanbul());
        TestUser big = createSignedInUser();
        TestUser viewer = createSignedInUser();

        // 2000 places in 32 areas of Germany and 3 provinces, 4000 check-ins and their visit rows, inserted directly.
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude,
                                   longitude, admin_area, province_code, country_code, last_synced_at, created_at)
                SELECT gen_random_uuid(), 'GOOGLE', 'bulk-' || i, 'Bulk ' || i, 'bulk ' || i, 'bulk ' || i, 'OTHER',
                       40 + (i % 1000) / 100.0, 10 + (i / 1000) / 10.0,
                       CASE WHEN i % 5 = 0 THEN NULL ELSE 'Area ' || (i % 40) END,
                       CASE WHEN i % 5 = 0 THEN (ARRAY['34', '06', '35'])[1 + i % 3] END,
                       CASE WHEN i % 5 = 0 THEN 'TR' ELSE 'DE' END, now(), now()
                FROM generate_series(1, 2000) AS i""");
        jdbc.update("""
                INSERT INTO checkin (id, user_id, place_id, client_request_id, device_lat, device_lng, device_accuracy_m,
                                     device_mocked, distance_m, scoring_eligible, created_at)
                SELECT gen_random_uuid(), ?, p.id, gen_random_uuid(), p.latitude, p.longitude, 5, false, 0, true,
                       now() - (n || ' hours')::interval
                FROM (SELECT id, latitude, longitude, row_number() OVER (ORDER BY external_id) AS rn
                      FROM place WHERE external_id LIKE 'bulk-%') p
                     CROSS JOIN generate_series(1, 2) AS n""", big.id());
        jdbc.update("""
                INSERT INTO user_place_visit (user_id, place_id, visit_count, first_visit_at, last_visit_at)
                SELECT user_id, place_id, count(*), min(created_at), max(created_at) FROM checkin
                WHERE user_id = ? AND deleted_at IS NULL GROUP BY user_id, place_id""", big.id());
        assertThat(rows("SELECT count(*) FROM checkin WHERE user_id = ?", big.id())).isEqualTo(4000);

        STATEMENTS.set(0);
        GraphQlResponse smallPlaces = places(viewer, small.id());
        int smallPlacesStatements = STATEMENTS.getAndSet(0);
        GraphQlResponse bigPlaces = places(viewer, big.id());
        int bigPlacesStatements = STATEMENTS.getAndSet(0);
        GraphQlResponse smallRegions = regions(viewer, small.id());
        int smallRegionsStatements = STATEMENTS.getAndSet(0);
        GraphQlResponse bigRegions = regions(viewer, big.id());
        int bigRegionsStatements = STATEMENTS.getAndSet(0);

        assertThat(smallPlaces.<List<Object>>path("$.data.visitedPlaces")).hasSize(1);
        assertThat(bigPlaces.<List<Object>>path("$.data.visitedPlaces")).hasSize(2000);
        assertThat(bigPlaces.<List<Integer>>path("$.data.visitedPlaces[*].visitCount")).containsOnly(2);
        assertThat(bigRegions.<List<Object>>path("$.data.visitedRegions.cities")).hasSize(32 + 3);
        assertThat(bigRegions.<List<Object>>path("$.data.visitedRegions.countries")).hasSize(2);
        assertThat(smallRegions.<List<Object>>path("$.data.visitedRegions.cities")).hasSize(1);
        assertThat(bigPlacesStatements).as("no per-place statements").isEqualTo(smallPlacesStatements);
        assertThat(bigRegionsStatements).as("no per-city statements").isEqualTo(smallRegionsStatements);
        assertThat(bigPlacesStatements).isBetween(1, 6);
        assertThat(bigRegionsStatements).isBetween(1, 8);
    }
}
