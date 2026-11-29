package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.gamification.GamificationViews.BadgeGroup;
import com.gezgin.gamification.GamificationViews.BadgeRuleType;
import com.gezgin.gamification.GamificationViews.BadgeTier;
import com.gezgin.gamification.GamificationViews.ChallengeRuleType;
import com.gezgin.gamification.GamificationViews.ChallengeSection;
import com.gezgin.gamification.GamificationViews.ChallengeStatus;
import com.gezgin.gamification.GamificationViews.ChallengeUnit;
import com.gezgin.gamification.GamificationViews.LeaderboardAudience;
import com.gezgin.gamification.GamificationViews.LeaderboardPeriod;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import graphql.schema.GraphQLEnumType;
import graphql.schema.GraphQLObjectType;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.GraphQlSource;

/**
 * The Phase 5 contract (API_CONTRACT section 10, "Gamification"): every operation needs a token and its document, which selects every
 * field of its payload, is valid against the schema and answers a signed-in caller (P5-02 to P5-06 made every stub real). The P3-01 gamification types only grew (D-056).
 */
class GamificationContractIT extends IntegrationTestBase {

    private static final String ID = "3f2c1b9e-5d44-4c63-9f1a-0a1b2c3d4e5f";

    private static final String PAGE_INFO = "pageInfo { hasNextPage endCursor }";

    private static final String BADGE = """
            id code name group tier artworkKey rewardPoints description inCollection""";

    private static final String USER = """
            id username firstName lastName bio avatar { id url thumbnailUrl width height } cover { id url }
            isPrivate hometown { code name artworkKey } followersCount followingCount uniquePlacesCount checkInsCount
            earnedBadgesCount totalPoints socialLinks { platform url } viewerRelationship isContentHidden
            followsViewer hasRequestedViewer""";

    private static final String USER_BADGE = "badge { " + BADGE
            + " } isEarned earnedAt month progress { current target }";

    private static final String PLACE = """
            id name category { code name iconKey } address locality adminArea provinceCode countryCode latitude longitude
            photo { url attribution } grantsBadge obtainableBadges { %s } viewerVisitCount viewerFirstVisitAt
            viewerLastVisitAt""".formatted(BADGE);

    private static final String CITY = """
            code name provinceCode countryCode placesCount badge { %s } placeGroups { group placesCount }"""
            .formatted(BADGE);

    private static final String CHALLENGE = """
            id title current target status rewardPoints rewardBadge { %s } endsAt description ruleType unit startsAt
            completedAt remainingSeconds periodMonth""".formatted(BADGE);

    private static final String VIEWER = "viewer { isRanked rank points specialBadge { " + USER_BADGE + " } }";

    /** The operations that are real: the document is valid and they answer without error for a signed-in viewer. */
    static Stream<Arguments> implementedOperations() {
        return Stream.of(
                Arguments.of("leaderboard", """
                        { leaderboard(audience: FRIENDS, period: THIS_MONTH, first: 10) { audience period
                          month edges { cursor node { rank user { %s } points specialBadge { %s } } } %s %s } }"""
                        .formatted(USER, USER_BADGE, PAGE_INFO, VIEWER)),
                Arguments.of("leaderboard with defaults",
                        "{ leaderboard(audience: GLOBAL, period: ALL_TIME) { %s } }".formatted(VIEWER)),
                Arguments.of("pointHistory", """
                        { pointHistory(first: 10) { edges { cursor node { id amount reason reversedReason
                          createdAt month placeName badge { %s } challengeTitle } } %s totalPoints monthlyPoints } }"""
                        .formatted(BADGE, PAGE_INFO)),
                Arguments.of("pointHistory with defaults", "{ pointHistory { totalPoints } }"),
                Arguments.of("challenges", """
                        { challenges(section: PAST, first: 10) { edges { cursor node { %s } } %s } }"""
                        .formatted(CHALLENGE, PAGE_INFO)),
                Arguments.of("challenges with defaults", "{ challenges(section: ACTIVE) { %s } }".formatted(PAGE_INFO)));
    }

    @ParameterizedTest(name = "{0} requires a token")
    @MethodSource("implementedOperations")
    void everyOperationRejectsAnonymousCallers(String name, String document) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @ParameterizedTest(name = "{0} is real and answers a new user an empty ledger without error")
    @MethodSource("implementedOperations")
    void implementedOperationsAnswerWithoutError(String name, String document) {
        TestUser user = createSignedInUser();

        GraphQlResponse response = graphql(document, user.accessToken());

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    /** P5-03: the two badge operations are real; their documents select every field and answer a signed-in viewer. */
    @Test
    void theBadgeOperationsAreRealAndTheirDocumentsSelectEveryField() {
        TestUser user = createSignedInUser();
        String badgeId = jdbc.queryForObject("SELECT id::text FROM badge WHERE code = 'LM_GALATA'", String.class);

        GraphQlResponse collection = graphql("""
                { badgeCollection(userId: "%s") { badges { %s } earnedCount totalCount
                  hometown { code name artworkKey } monthlyBadges { %s } isContentHidden } }"""
                .formatted(user.id(), USER_BADGE, USER_BADGE), user.accessToken());
        GraphQlResponse detail = graphql("""
                { badge(id: "%s", userId: "%s", month: "2026-10") { badge { %s } isEarned earnedAt month
                  progress { current target }
                  condition { rule target fromHour toHour categories { code name iconKey } text }
                  relatedPlace { %s } relatedCity { %s } isContentHidden } }"""
                .formatted(badgeId, user.id(), BADGE, PLACE, CITY), user.accessToken());
        GraphQlResponse own = graphql("{ badge(id: \"%s\") { isEarned } }".formatted(badgeId), user.accessToken());

        assertThat(collection.value("$.errors")).as(collection.body()).isNull();
        assertThat(detail.value("$.errors")).as(detail.body()).isNull();
        assertThat(own.value("$.errors")).as(own.body()).isNull();
        assertThat(graphql("{ badge(id: \"%s\") { isEarned } }".formatted(badgeId)).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    /** P5-06: the document selects every field and answers the viewer own statistics; an anonymous call is UNAUTHENTICATED. */
    @Test
    void userStatisticsIsRealAndItsDocumentSelectsEveryField() {
        TestUser user = createSignedInUser();
        String document = """
                { userStatistics(userId: \"%s\") { totalCheckIns uniquePlaces citiesVisited countriesVisited
                  totalPoints monthlyPoints month badgesEarned challengesCompleted
                  mostVisitedPlace { place { %s } visitCount }
                  mostVisitedCity { key name provinceCode countryCode visitCount }
                  longestStreakDays categoryDistribution { category { code name iconKey } placesCount }
                  provinces { visited total visitedCodes } } }""";

        GraphQlResponse response = graphql(document.formatted(user.id(), PLACE), user.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Integer) response.path("$.data.userStatistics.provinces.total")).isEqualTo(81);
        assertThat(graphql(document.formatted(user.id(), PLACE)).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    /** P5-06: the statistics of an unknown user are NOT_FOUND and a malformed id is a validation error on {@code userId}. */
    @Test
    void userStatisticsRejectsAnUnknownUserAndAMalformedId() {
        TestUser user = createSignedInUser();

        assertThat(graphql("{ userStatistics(userId: \"%s\") { totalCheckIns } }".formatted(ID), user.accessToken()).errorCode())
                .isEqualTo("NOT_FOUND");
        GraphQlResponse malformed = graphql("{ userStatistics(userId: \"nope\") { totalCheckIns } }", user.accessToken());
        assertThat(malformed.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(malformed.<List<java.util.Map<String, String>>>path("$.errors[0].extensions.fields"))
                .extracting(f -> f.get("field")).containsExactly("userId");
        assertThat(graphql("{ userStatistics { totalCheckIns } }", user.accessToken()).errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void documentsThatBreakTheContractAreRejectedBeforeTheResolver() {
        TestUser user = createSignedInUser();

        // Required arguments, enums outside the schema and fields that do not exist are VALIDATION_FAILED, not stubs.
        assertThat(graphql("{ badgeCollection { earnedCount } }", user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ challenges { pageInfo { hasNextPage } } }", user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ challenges(section: SOON) { pageInfo { hasNextPage } } }", user.accessToken())
                .errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ leaderboard(audience: GLOBAL) { viewer { isRanked } } }", user.accessToken())
                .errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ leaderboard(audience: NEARBY, period: ALL_TIME) { viewer { isRanked } } }",
                user.accessToken()).errorCode()).isEqualTo("VALIDATION_FAILED");
        // The ledger of another user and the image of a badge do not exist in the contract.
        assertThat(graphql("{ pointHistory(userId: \"%s\") { totalPoints } }".formatted(ID), user.accessToken())
                .errorCode()).isEqualTo("VALIDATION_FAILED");
        // Challenge progress is the viewer's own: no argument names another user (PrivacyEnumerationIT classifies it OWN).
        assertThat(graphql("{ challenges(section: ACTIVE, userId: \"%s\") { pageInfo { hasNextPage } } }".formatted(ID),
                user.accessToken()).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ badge(id: \"%s\") { badge { imageUrl } } }".formatted(ID), user.accessToken())
                .errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    // ---- the schema only grew ------------------------------------------------------------------------

    @Autowired
    GraphQlSource graphQlSource;

    private List<String> fieldsOf(String type) {
        return ((GraphQLObjectType) graphQlSource.schema().getType(type)).getFieldDefinitions().stream()
                .map(f -> f.getName()).toList();
    }

    private List<String> valuesOf(String enumName) {
        return ((GraphQLEnumType) graphQlSource.schema().getType(enumName)).getValues().stream()
                .map(v -> v.getName()).toList();
    }

    @Test
    void theP3GamificationTypesOnlyGrew_D056() {
        assertThat(fieldsOf("BadgeSummary")).contains("id", "code", "name", "group", "tier", "artworkKey",
                "rewardPoints");
        assertThat(fieldsOf("ChallengeSummary")).contains("id", "title", "current", "target", "status", "rewardPoints",
                "rewardBadge", "endsAt");
        assertThat(fieldsOf("PointsBreakdown")).containsExactlyInAnyOrder("lines", "total");
        assertThat(fieldsOf("PointLine")).containsExactlyInAnyOrder("reason", "amount");
        assertThat(valuesOf("PointReason")).contains("CHECKIN_BASE", "CHECKIN_WITH_PHOTO", "FIRST_VISIT_PLACE",
                "FIRST_VISIT_CITY", "FIRST_VISIT_COUNTRY", "BADGE_STANDARD", "BADGE_SPECIAL", "CHALLENGE_COMPLETED",
                "REVERSAL");
        assertThat(fieldsOf("CheckInResult")).contains("checkIn", "isReplay", "scoringEligible", "nonScoringReason",
                "points", "newBadges", "completedChallenges", "challengeProgress", "user");
    }

    @Test
    void theJavaEnumsAgreeWithTheSchemaEnums() {
        assertThat(valuesOf("BadgeGroup")).containsExactlyElementsOf(names(BadgeGroup.values()));
        assertThat(valuesOf("BadgeTier")).containsExactlyElementsOf(names(BadgeTier.values()));
        assertThat(valuesOf("BadgeRuleType")).containsExactlyElementsOf(names(BadgeRuleType.values()));
        assertThat(valuesOf("ChallengeStatus")).containsExactlyElementsOf(names(ChallengeStatus.values()));
        assertThat(valuesOf("ChallengeRuleType")).containsExactlyElementsOf(names(ChallengeRuleType.values()));
        assertThat(valuesOf("ChallengeUnit")).containsExactlyElementsOf(names(ChallengeUnit.values()));
        assertThat(valuesOf("ChallengeSection")).containsExactlyElementsOf(names(ChallengeSection.values()));
        assertThat(valuesOf("LeaderboardAudience")).containsExactlyElementsOf(names(LeaderboardAudience.values()));
        assertThat(valuesOf("LeaderboardPeriod")).containsExactlyElementsOf(names(LeaderboardPeriod.values()));
    }

    /** BR-10.6: the viewer's own entry is not optional in a leaderboard response. */
    @Test
    void everyLeaderboardResponseCarriesTheViewerEntry_BR10_6() {
        var viewer = ((GraphQLObjectType) graphQlSource.schema().getType("LeaderboardConnection"))
                .getFieldDefinition("viewer");

        assertThat(graphql.schema.GraphQLTypeUtil.isNonNull(viewer.getType())).isTrue();
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }
}
