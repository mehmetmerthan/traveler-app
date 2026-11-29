package com.gezgin.feed;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The shared control-character check on free-text inputs (API_CONTRACT section 11, "Control characters"). */
class ControlCharactersIT extends FeedTestBase {

    private static void assertCharactersRule(GraphQlResponse response, String field) {
        assertThat(response.errorCode()).as(response.body()).isEqualTo("VALIDATION_FAILED");
        assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo(field);
        assertThat((String) response.path("$.errors[0].extensions.fields[0].rule")).isEqualTo("Characters");
    }

    @Test
    void aNulOrOtherControlCharacterInACommentIsAValidationErrorNotAServerError() {
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(author);

        for (String body : new String[] {"a\u0000b", "\u0000", "bell\u0007", "del\u007f"}) {
            assertCharactersRule(comment(author, checkIn, body), "body");
        }
        assertThat(count("SELECT count(*) FROM comment")).isZero();
    }

    @Test
    void newlinesTabsAndAccentedTextAreAllowed() {
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(author);

        GraphQlResponse response = comment(author, checkIn, "Satır 1\n\tSatır 2 çşğ");

        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    @Test
    void aNulInACheckInCaptionIsAValidationError() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = Map.of("clientRequestId", UUID.randomUUID().toString(), "placeId", place().toString(),
                "caption", "hi\u0000there",
                "position", Map.of("latitude", 41.0, "longitude", 29.0, "accuracyMeters", 10.0, "isMocked", false));

        GraphQlResponse response = graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { checkIn { id } } }""",
                Map.of("input", input), token(user));

        assertCharactersRule(response, "caption");
        assertThat(count("SELECT count(*) FROM checkin")).isZero();
    }

    @Test
    void aNulInAProfileBioIsAValidationError() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = graphql("""
                mutation($input: UpdateProfileInput!) { updateProfile(input: $input) { user { id } } }""",
                Map.of("input", Map.of("bio", "x\u0000y")), token(user));

        assertCharactersRule(response, "bio");
    }

    @Test
    void aNulInSearchTextIsRejected() {
        TestUser user = createSignedInUser();

        assertCharactersRule(graphql("query($t: String!) { searchPlaces(text: $t) { __typename } }",
                Map.of("t", "ab\u0000"), token(user)), "text");
    }
}
