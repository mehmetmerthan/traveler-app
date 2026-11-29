package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The places, check-in and visit-map contract (API_CONTRACT section 10): every operation needs a token, is mapped and
 * answers a schema-valid document. The places operations (P3-02) and the check-in operations (P3-03) are implemented and
 * tested by behavior in the place package and in {@code CheckInCreateIT}, {@code CheckInEditIT}, {@code CheckInDeleteIT} and
 * {@code CheckInReadIT}; here they only keep the authentication case. The visit-map queries still answer NOT_IMPLEMENTED
 * until P3-07 replaces them, and this class replaces their stub assertions then.
 */
class CheckInContractIT extends IntegrationTestBase {

    private static final String ID = "3f2c1b9e-5d44-4c63-9f1a-0a1b2c3d4e5f";

    private static final String PLACE_FIELDS = """
            id name category { code name iconKey } address locality adminArea provinceCode countryCode
            latitude longitude photo { url attribution } grantsBadge
            obtainableBadges { id code name group tier artworkKey rewardPoints }
            viewerVisitCount viewerFirstVisitAt viewerLastVisitAt""";

    private static final String USER_FIELDS = "id username firstName lastName isContentHidden viewerRelationship";

    private static final String CHECK_IN_FIELDS = """
            id author { %s } place { %s } caption photos { id url thumbnailUrl width height }
            createdAt editedAt viewerCanEdit viewerCanDelete""".formatted(USER_FIELDS, PLACE_FIELDS);

    private static final String CONNECTION = "{ edges { cursor node { " + CHECK_IN_FIELDS
            + " } } pageInfo { hasNextPage endCursor } }";

    private static final String BADGE = "id code name group tier artworkKey rewardPoints";

    private static final String CHALLENGE =
            "id title current target status rewardPoints rewardBadge { " + BADGE + " } endsAt";

    private static final String RESULT = """
            { checkIn { %s } isReplay scoringEligible nonScoringReason points { lines { reason amount } total }
              newBadges { %s } completedChallenges { %s } challengeProgress { %s } user { %s } }"""
            .formatted(CHECK_IN_FIELDS, BADGE, CHALLENGE, CHALLENGE, USER_FIELDS);

    /** Every operation of the contract with a schema-valid document. */
    static Stream<Arguments> operations() {
        return Stream.of(
                Arguments.of("placeCategories", "{ placeCategories { code name iconKey } }"),
                Arguments.of("nearbyPlaces", """
                        { nearbyPlaces(position: { latitude: 39.9, longitude: 32.8 }, query: "ana", limit: 10)
                          { distanceMeters place { %s } } }""".formatted(PLACE_FIELDS)),
                Arguments.of("nearbyPlaces with defaults", """
                        { nearbyPlaces(position: { latitude: 39.9, longitude: 32.8 }) { distanceMeters } }"""),
                Arguments.of("searchPlaces", """
                        { searchPlaces(text: "anit", near: { latitude: 39.9, longitude: 32.8 }, limit: 5)
                          { distanceMeters place { %s } } }""".formatted(PLACE_FIELDS)),
                Arguments.of("searchPlaces without position", "{ searchPlaces(text: \"anit\") { distanceMeters } }"),
                Arguments.of("place", "{ place(id: \"%s\") { %s } }".formatted(ID, PLACE_FIELDS)),
                Arguments.of("checkInRules", "{ checkInRules { maxPhotos captionMaxLength maxUploadBytes } }"),
                Arguments.of("checkIn", "{ checkIn(id: \"%s\") { %s } }".formatted(ID, CHECK_IN_FIELDS)),
                Arguments.of("userCheckIns", "{ userCheckIns(userId: \"%s\", first: 10, after: \"x\") %s }"
                        .formatted(ID, CONNECTION)),
                Arguments.of("userCheckIns at a place", "{ userCheckIns(userId: \"%s\", placeId: \"%s\") %s }"
                        .formatted(ID, ID, CONNECTION)),
                Arguments.of("placeCheckIns", "{ placeCheckIns(placeId: \"%s\") %s }".formatted(ID, CONNECTION)),
                Arguments.of("visitedPlaces", """
                        { visitedPlaces(userId: "%s") { placeId name category latitude longitude visitCount
                          firstVisitAt lastVisitAt } }""".formatted(ID)),
                Arguments.of("visitedRegions", """
                        { visitedRegions(userId: "%s") { cities { key name provinceCode countryCode placesCount
                          lastVisitAt } countries { countryCode name placesCount lastVisitAt } } }""".formatted(ID)),
                Arguments.of("createCheckIn", """
                        mutation { createCheckIn(input: { clientRequestId: "%s", placeId: "%s",
                          position: { latitude: 39.9, longitude: 32.8, accuracyMeters: 12.5, isMocked: false },
                          caption: "Hello", mediaIds: ["%s"] }) %s }""".formatted(ID, ID, ID, RESULT)),
                Arguments.of("createCheckIn without optional fields", """
                        mutation { createCheckIn(input: { clientRequestId: "%s", placeId: "%s" }) %s }"""
                        .formatted(ID, ID, RESULT)),
                Arguments.of("updateCheckIn", """
                        mutation { updateCheckIn(input: { checkInId: "%s", caption: "New", mediaIds: [] })
                          { checkIn { %s } } }""".formatted(ID, CHECK_IN_FIELDS)),
                Arguments.of("deleteCheckIn", """
                        mutation { deleteCheckIn(input: { checkInId: "%s" }) { success user { %s } } }"""
                        .formatted(ID, USER_FIELDS)));
    }

    @ParameterizedTest(name = "{0} requires a token")
    @MethodSource("operations")
    void everyOperationRejectsAnonymousCallers(String name, String document) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    /** The operations that P3-02 and P3-03 implemented; their behavior is tested in the place and check-in packages. */
    private static final java.util.Set<String> IMPLEMENTED = java.util.Set.of("placeCategories", "nearbyPlaces",
            "nearbyPlaces with defaults", "searchPlaces", "searchPlaces without position", "place", "checkInRules",
            "checkIn", "userCheckIns", "userCheckIns at a place", "placeCheckIns", "createCheckIn",
            "createCheckIn without optional fields", "updateCheckIn", "deleteCheckIn");

    static Stream<Arguments> notImplementedOperations() {
        return operations().filter(arguments -> !IMPLEMENTED.contains((String) arguments.get()[0]));
    }

    @ParameterizedTest(name = "{0} is mapped and not implemented yet")
    @MethodSource("notImplementedOperations")
    void everyOperationIsMappedAndNotImplemented(String name, String document) {
        TestUser user = createSignedInUser();

        GraphQlResponse response = graphql(document, user.accessToken());

        assertThat(response.status()).isEqualTo(200);
        // A schema or binding problem would answer VALIDATION_FAILED or INTERNAL_ERROR instead.
        assertThat(response.errorCode()).isEqualTo("NOT_IMPLEMENTED");
    }

    @Test
    void documentsThatBreakTheSchemaAreRejectedBeforeTheResolver() {
        TestUser user = createSignedInUser();

        // The position and the request id are required: a document without them is invalid, not NOT_IMPLEMENTED.
        assertThat(graphql("{ nearbyPlaces { distanceMeters } }", user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("mutation { createCheckIn(input: { placeId: \"%s\" }) { isReplay } }".formatted(ID),
                        user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        // The device position has no output field anywhere (BR-3.11).
        assertThat(graphql("{ checkIn(id: \"%s\") { devicePosition { latitude } } }".formatted(ID),
                        user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
    }
}
