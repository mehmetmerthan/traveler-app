package com.gezgin.common.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.SharedPostgres;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.autoconfigure.GraphQlSourceBuilderCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.execution.SchemaReport;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The context starts with only the real contract (no probe schema) and every schema field has a
 * resolver: the schema inspection report lists no unmapped field.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(SchemaMappingTest.Capture.class)
class SchemaMappingTest {

    static final AtomicReference<SchemaReport> REPORT = new AtomicReference<>();

    @TestConfiguration(proxyBeanMethods = false)
    static class Capture {

        @Bean
        GraphQlSourceBuilderCustomizer schemaReportCapture() {
            return builder -> builder.inspectSchemaMappings(REPORT::set);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.register(registry);
        com.gezgin.support.TestMediaDirectory.register(registry);
    }

    @Autowired
    org.springframework.graphql.execution.GraphQlSource graphQlSource;

    @Test
    void contextStartsAndEverySchemaFieldIsMapped() {
        SchemaReport report = REPORT.get();

        assertThat(graphQlSource.schema().getQueryType().getFieldDefinition("ping")).isNotNull();
        assertThat(report).as("schema inspection ran").isNotNull();
        assertThat(report.unmappedFields()).isEmpty();
        assertThat(report.unmappedArguments()).isEmpty();
        assertThat(report.fieldNullnessErrors()).isEmpty();
        assertThat(report.unmappedRegistrations()).isEmpty();
    }

    @Test
    void realContractContainsNoTestOnlyFields() {
        assertThat(graphQlSource.schema().getQueryType().getFieldDefinitions())
                .extracting(f -> f.getName())
                // The non-admin roots are pinned here; the admin roots are pinned in the two exact lists below.
                .filteredOn(name -> !name.startsWith("admin"))
                .containsExactlyInAnyOrder(
                        "ping",
                        "appInfo",
                        "me",
                        "user",
                        "provinces",
                        "notificationPreferences",
                        "staticPage",
                        "placeCategories",
                        "nearbyPlaces",
                        "searchPlaces",
                        "place",
                        "checkInRules",
                        "checkIn",
                        "userCheckIns",
                        "placeCheckIns",
                        "visitedPlaces",
                        "visitedRegions",
                        "followers",
                        "following",
                        "incomingFollowRequests",
                        "incomingFollowRequestCount",
                        "blockedUsers",
                        "homeFeed",
                        "checkInLikers",
                        "comments",
                        "commentRules",
                        "searchUsers",
                        "searchCities",
                        "exploreSections",
                        "exploreSection",
                        "city",
                        "notifications",
                        "notification",
                        "unreadNotificationCount",
                        "badgeCollection",
                        "badge",
                        "challenges",
                        "leaderboard",
                        "userStatistics",
                        "pointHistory");
        // P6-01: the admin roots are pinned exactly, too (AdminAuthorizationIT proves the role of each).
        assertThat(graphQlSource.schema().getQueryType().getFieldDefinitions())
                .extracting(f -> f.getName())
                .filteredOn(name -> name.startsWith("admin"))
                .containsExactlyInAnyOrder("adminUsers", "adminBadges", "adminChallengeTemplates", "adminChallenges",
                        "adminPointRules", "adminConfig", "adminPlaces", "adminPlaceCategories", "adminReports",
                        "adminFlaggedCheckIns", "adminClosedMonths", "adminMonthlyLeaderboard", "adminUsageStats", "adminFeedback",
                        "adminAuditLog");
        assertThat(graphQlSource.schema().getMutationType().getFieldDefinitions())
                .extracting(f -> f.getName())
                .filteredOn(name -> name.startsWith("admin"))
                .containsExactlyInAnyOrder("adminSuspendUser", "adminUnsuspendUser", "adminCreateBadge", "adminUpdateBadge",
                        "adminCreateChallengeTemplate", "adminUpdateChallengeTemplate", "adminCreateChallenge",
                        "adminUpdatePointRule", "adminUpdateConfig", "adminUpdatePlace", "adminUpdatePlaceCategory",
                        "adminResolveReport", "adminRemoveContent");
        assertThat(graphQlSource.schema().getMutationType().getFieldDefinitions())
                .extracting(f -> f.getName())
                // The non-admin roots are pinned here; the admin roots are pinned in the two exact lists below.
                .filteredOn(name -> !name.startsWith("admin"))
                .containsExactlyInAnyOrder(
                        "register",
                        "verifyEmail",
                        "resendVerificationCode",
                        "login",
                        "refreshSession",
                        "logout",
                        "requestPasswordReset",
                        "resetPassword",
                        "changePassword",
                        "deleteAccount",
                        "updateProfile",
                        "setProfilePrivacy",
                        "setHometown",
                        "setSocialLinks",
                        "setLanguage",
                        "updateNotificationPreference",
                        "sendFeedback",
                        "createCheckIn",
                        "updateCheckIn",
                        "deleteCheckIn",
                        "follow",
                        "unfollow",
                        "removeFollower",
                        "cancelFollowRequest",
                        "acceptFollowRequest",
                        "rejectFollowRequest",
                        "blockUser",
                        "unblockUser",
                        "likeCheckIn",
                        "unlikeCheckIn",
                        "addComment",
                        "deleteComment",
                        "markNotificationRead",
                        "markAllNotificationsRead",
                        "registerPushToken",
                        "unregisterPushToken",
                        "reportContent");
    }

    /** BR-3.11: the device position of a check-in has no output field in any type. */
    @Test
    void noOutputTypeExposesTheDevicePosition() {
        var checkIn = (graphql.schema.GraphQLObjectType) graphQlSource.schema().getType("CheckIn");
        assertThat(checkIn.getFieldDefinitions())
                .extracting(f -> f.getName())
                .containsExactlyInAnyOrder("id", "author", "place", "caption", "photos", "createdAt", "editedAt",
                        "viewerCanEdit", "viewerCanDelete", "likeCount", "commentCount", "viewerHasLiked");
        var result = (graphql.schema.GraphQLObjectType) graphQlSource.schema().getType("CheckInResult");
        assertThat(result.getFieldDefinitions())
                .extracting(f -> f.getName())
                .noneMatch(name -> name.toLowerCase().contains("position") || name.toLowerCase().contains("device")
                        || name.toLowerCase().contains("accuracy"));
        assertThat(graphQlSource.schema().getType("CheckInPositionInput"))
                .isInstanceOf(graphql.schema.GraphQLInputObjectType.class);
    }
}
