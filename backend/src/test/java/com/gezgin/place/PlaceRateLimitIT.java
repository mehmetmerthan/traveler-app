package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** RATE_LIMITED of nearbyPlaces and searchPlaces: a configurable per-user limit protects the provider cost. */
@TestPropertySource(properties = "gezgin.places.limits.searches-per-user-per-minute=4")
class PlaceRateLimitIT extends PlaceTestBase {

    @Test
    void theFifthSearchInAMinuteIsRateLimitedAndTheWindowReopens() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 4; i++) {
            assertThat(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG).errorCodeOrNull()).isNull();
        }

        GraphQlResponse limited = nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);

        assertThat(limited.status()).isEqualTo(200);
        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(limited.<Integer>path("$.errors[0].extensions.retryAfterSeconds")).isBetween(1, 60);

        clock.advance(Duration.ofSeconds(61));
        assertThat(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG).errorCodeOrNull()).isNull();
    }

    @Test
    void nearbyAndSearchShareTheBudgetAndEachUserHasHisOwn() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);
        nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG);
        search(user.accessToken(), "ayasofya", null, null, null);
        search(user.accessToken(), "ayasofya", null, null, null);

        assertThat(search(user.accessToken(), "ayasofya", null, null, null).errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG).errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(nearby(other.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG).errorCodeOrNull()).isNull();
    }

    @Test
    void invalidRequestsAndPlaceDetailDoNotUseTheBudget() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 10; i++) {
            assertThat(nearby(user.accessToken(), 95.0, 0.0).errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(place(user.accessToken(), seededPlaceId("LM_GALATA").toString()).errorCodeOrNull()).isNull();
        }

        assertThat(nearby(user.accessToken(), SULTANAHMET_LAT, SULTANAHMET_LNG).errorCodeOrNull()).isNull();
    }
}
